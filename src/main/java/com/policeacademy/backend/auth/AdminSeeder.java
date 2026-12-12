package com.policeacademy.backend.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminSeeder implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    @Value("${ADMIN_EMAIL:}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD:}")
    private String adminPassword;

    public AdminSeeder(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail.isBlank() || adminPassword.length() < 10) {
            return;
        }
        Integer existing = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE lower(email) = lower(?)",
                Integer.class, adminEmail);
        if (existing != null && existing > 0) {
            return;
        }
        Long userId = jdbc.queryForObject(
                "INSERT INTO users (email, password_hash, enabled) VALUES (?, ?, TRUE) RETURNING id",
                Long.class, adminEmail, encoder.encode(adminPassword));
        jdbc.update(
                "INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE name = 'ADMIN'",
                userId);
        System.out.println("First admin account created: " + adminEmail);
    }
}