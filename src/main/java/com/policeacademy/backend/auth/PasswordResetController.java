package com.policeacademy.backend.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@RestController
public class PasswordResetController {

    public record ForgotRequest(@NotBlank @Email String email) {
    }

    private final JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Autowired
    private com.policeacademy.backend.notification.MailService mail;

    public PasswordResetController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping("/api/public/forgot-password")
    @Transactional
    public Map<String, Object> forgot(@Valid @RequestBody ForgotRequest request) throws Exception {
        List<Long> users = jdbc.queryForList(
                "SELECT id FROM users WHERE lower(email) = lower(?) AND enabled",
                Long.class, request.email().trim());

        if (!users.isEmpty() && !askedRecently(users.get(0))) {
            Long userId = users.get(0);
            jdbc.update("UPDATE activation_tokens SET used_at = now() "
                    + "WHERE user_id = ? AND used_at IS NULL", userId);

            byte[] raw = new byte[32];
            new SecureRandom().nextBytes(raw);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            jdbc.update("INSERT INTO activation_tokens (user_id, token_hash, expires_at) "
                    + "VALUES (?, ?, now() + interval '30 minutes')", userId, HexFormat.of().formatHex(hash));

            mail.sendLink(request.email().trim(), "Reset your academy password",
                    "Open this link to choose a new password. It works once and expires in 30 minutes.",
                    "/activate?token=" + token);
        }
        // Same answer either way, so nobody can find out which emails have accounts
        return Map.of("message", "If that account exists, a reset link has been created.");
    }

    private boolean askedRecently(Long userId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM activation_tokens "
                        + "WHERE user_id = ? AND created_at > now() - interval '2 minutes'",
                Integer.class, userId);
        return count != null && count > 0;
    }
}