package com.policeacademy.backend.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> sender;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @Value("${spring.mail.username:}")
    private String fromAddress;

    public MailService(ObjectProvider<JavaMailSender> sender) {
        this.sender = sender;
    }

    /** Emails a link. If a database change is in progress, waits until it has been saved. */
    public void sendLink(String to, String subject, String message, String path) {
        String link = frontendUrl + path;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deliver(to, subject, message, link);
                }
            });
        } else {
            deliver(to, subject, message, link);
        }
    }

    private void deliver(String to, String subject, String message, String link) {
        JavaMailSender mailSender = sender.getIfAvailable();
        if (mailSender == null || fromAddress.isBlank()) {
            log.info("EMAIL NOT CONFIGURED (dev only). To: {} Link: {}", to, link);
            return;
        }
        try {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(fromAddress);
            mail.setTo(to);
            mail.setSubject(subject);
            mail.setText(message + "\n\n" + link
                    + "\n\nIf you did not expect this email, you can ignore it.");
            mailSender.send(mail);
            log.info("Email sent to {}", to);
        } catch (Exception e) {
            log.error("Could not send email to {}: {}", to, e.getMessage());
        }
    }
}