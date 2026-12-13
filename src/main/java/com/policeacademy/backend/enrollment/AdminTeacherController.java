package com.policeacademy.backend.enrollment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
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
public class AdminTeacherController {

    public record TeacherRequest(@NotBlank @Email String email) {
    }

    public record AssignRequest(@NotNull Long userId) {
    }

    private final JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Autowired
    private com.policeacademy.backend.notification.MailService mail;

    public AdminTeacherController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping("/api/admin/teachers")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createTeacher(@Valid @RequestBody TeacherRequest request) throws Exception {
        String email = request.email().trim();
        Integer taken = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE lower(email) = lower(?)", Integer.class, email);
        if (taken != null && taken > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already has an account");
        }
        Long userId = jdbc.queryForObject(
                "INSERT INTO users (email, enabled) VALUES (?, FALSE) RETURNING id", Long.class, email);
        jdbc.update("INSERT INTO user_roles (user_id, role_id) "
                + "SELECT ?, id FROM roles WHERE name = 'TEACHER'", userId);

        byte[] raw = new byte[32];
        new SecureRandom().nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        jdbc.update("INSERT INTO activation_tokens (user_id, token_hash, expires_at) "
                + "VALUES (?, ?, now() + interval '48 hours')", userId, sha256(token));

        mail.sendLink(email, "Your academy teacher account",
                "Open this link to set your password. It works once and expires in 48 hours.",
                "/activate?token=" + token);
        return Map.of("userId", userId, "message", "Teacher created (activation link in server console)");
    }

    @GetMapping("/api/admin/teachers")
    public List<Map<String, Object>> teachers() {
        return jdbc.queryForList(
                "SELECT u.id, u.email, u.enabled FROM users u "
                        + "JOIN user_roles ur ON ur.user_id = u.id "
                        + "JOIN roles r ON r.id = ur.role_id AND r.name = 'TEACHER' "
                        + "ORDER BY u.email");
    }

    @PostMapping("/api/admin/batches/{batchId}/teachers")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> assign(@PathVariable long batchId, @Valid @RequestBody AssignRequest request) {
        Integer batch = jdbc.queryForObject(
                "SELECT count(*) FROM batches WHERE id = ?", Integer.class, batchId);
        if (batch == null || batch == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Batch not found");
        }
        Integer isTeacher = jdbc.queryForObject(
                "SELECT count(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id "
                        + "WHERE ur.user_id = ? AND r.name = 'TEACHER'", Integer.class, request.userId());
        if (isTeacher == null || isTeacher == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User is not a teacher");
        }
        try {
            jdbc.update("INSERT INTO batch_teachers (batch_id, user_id) VALUES (?, ?)",
                    batchId, request.userId());
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Teacher already assigned");
        }
        return Map.of("batchId", batchId, "userId", request.userId());
    }

    private static String sha256(String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }
}