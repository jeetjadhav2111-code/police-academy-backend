package com.policeacademy.backend.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@RestController
public class ActivationController {

    public record ActivateRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 10, max = 72) String password) {
    }

    private final JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Autowired
    private com.policeacademy.backend.notification.MailService mail;
    private final PasswordEncoder encoder;

    public ActivationController(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @PostMapping("/api/admin/students/{id}/activation")
    @Transactional
    public Map<String, Object> issue(@PathVariable long id) throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT email, user_id FROM students WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        String email = (String) rows.get(0).get("email");
        Long userId = (Long) rows.get(0).get("user_id");
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student has no email");
        }

        if (userId == null) {
            Integer taken = jdbc.queryForObject(
                    "SELECT count(*) FROM users WHERE lower(email) = lower(?)", Integer.class, email);
            if (taken != null && taken > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already has an account");
            }
            userId = jdbc.queryForObject(
                    "INSERT INTO users (email, enabled) VALUES (?, FALSE) RETURNING id",
                    Long.class, email);
            jdbc.update("INSERT INTO user_roles (user_id, role_id) "
                    + "SELECT ?, id FROM roles WHERE name = 'STUDENT'", userId);
            jdbc.update("UPDATE students SET user_id = ? WHERE id = ?", userId, id);
        } else {
            Boolean enabled = jdbc.queryForObject(
                    "SELECT enabled FROM users WHERE id = ?", Boolean.class, userId);
            if (Boolean.TRUE.equals(enabled)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Account already activated");
            }
        }

        jdbc.update("UPDATE activation_tokens SET used_at = now() "
                + "WHERE user_id = ? AND used_at IS NULL", userId);

        byte[] raw = new byte[32];
        new SecureRandom().nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        jdbc.update("INSERT INTO activation_tokens (user_id, token_hash, expires_at) "
                + "VALUES (?, ?, now() + interval '48 hours')", userId, sha256(token));

        mail.sendLink(email, "Activate your academy account",
                "Open this link to set your password. It works once and expires in 48 hours.",
                "/activate?token=" + token);
        return Map.of("studentId", id, "message", "Activation link created (see server console)");
    }

    @PostMapping("/api/public/activate")
    @Transactional
    public Map<String, Object> activate(@Valid @RequestBody ActivateRequest request) throws Exception {
        List<Long> users = jdbc.queryForList(
                "UPDATE activation_tokens SET used_at = now() "
                        + "WHERE token_hash = ? AND used_at IS NULL AND expires_at > now() "
                        + "RETURNING user_id",
                Long.class, sha256(request.token()));
        if (users.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired link");
        }
        jdbc.update("UPDATE users SET password_hash = ?, enabled = TRUE WHERE id = ?",
                encoder.encode(request.password()), users.get(0));
        return Map.of("status", "ACTIVATED");
    }

    private static String sha256(String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }
}