package com.policeacademy.backend.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
public class ChatController {

    public record MessageRequest(@NotBlank @Size(max = 1000) String message) {
    }

    private final JdbcTemplate jdbc;

    public ChatController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/chat/batches")
    public List<Map<String, Object>> groups(Authentication auth) {
        long me = userId(auth);
        boolean admin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return jdbc.queryForList(
                "SELECT b.id, b.name FROM batches b WHERE ? "
                        + "OR EXISTS (SELECT 1 FROM batch_teachers bt WHERE bt.batch_id = b.id AND bt.user_id = ?) "
                        + "OR EXISTS (SELECT 1 FROM enrollments e JOIN students s ON s.id = e.student_id "
                        + "WHERE e.batch_id = b.id AND e.status = 'ACTIVE' AND s.user_id = ?) "
                        + "ORDER BY b.name",
                admin, me, me);
    }

    @GetMapping("/api/chat/batches/{batchId}/messages")
    public List<Map<String, Object>> messages(@PathVariable long batchId, Authentication auth) {
        requireMember(batchId, auth);
        return jdbc.queryForList(
                "SELECT * FROM (SELECT m.id, m.message, "
                        + "COALESCE(s.full_name, CASE WHEN EXISTS (SELECT 1 FROM user_roles ur "
                        + "JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = m.sender_id "
                        + "AND r.name = 'ADMIN') THEN 'Admin' ELSE 'Teacher' END) AS sender, "
                        + "to_char(m.sent_at AT TIME ZONE 'Asia/Kolkata', 'DD Mon HH24:MI') AS time "
                        + "FROM chat_messages m LEFT JOIN students s ON s.user_id = m.sender_id "
                        + "WHERE m.batch_id = ? ORDER BY m.id DESC LIMIT 50) latest ORDER BY id",
                batchId);
    }

    @PostMapping("/api/chat/batches/{batchId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> send(@PathVariable long batchId,
                                    @Valid @RequestBody MessageRequest request,
                                    Authentication auth) {
        requireMember(batchId, auth);
        jdbc.update("INSERT INTO chat_messages (batch_id, sender_id, message) VALUES (?, ?, ?)",
                batchId, userId(auth), request.message().trim());
        return Map.of("status", "SENT");
    }

    private void requireMember(long batchId, Authentication auth) {
        boolean member = groups(auth).stream()
                .anyMatch(b -> ((Number) b.get("id")).longValue() == batchId);
        if (!member) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not in this batch");
        }
    }

    private long userId(Authentication auth) {
        return jdbc.queryForObject(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, auth.getName());
    }
}