package com.policeacademy.backend.announcement;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
public class AnnouncementController {

    public record Request(@NotBlank @Size(max = 150) String title,
                          @NotBlank @Size(max = 2000) String message,
                          @NotNull @Pattern(regexp = "ALL|GROUND|TECHNICAL|BATCH") String audience,
                          Long batchId) {
    }

    private final JdbcTemplate jdbc;

    public AnnouncementController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/announcements")
    public List<Map<String, Object>> list(Authentication auth) {
        long me = userId(auth);
        return jdbc.queryForList(
                "SELECT a.id, a.title, a.message, a.audience, b.name AS batch, "
                        + "a.published_at::date::text AS date FROM announcements a "
                        + "LEFT JOIN batches b ON b.id = a.batch_id "
                        + "WHERE a.status = 'PUBLISHED' AND (? OR a.audience = 'ALL' OR a.created_by = ? "
                        + "OR EXISTS (SELECT 1 FROM enrollments e JOIN students s ON s.id = e.student_id "
                        + "WHERE s.user_id = ? AND e.status = 'ACTIVE' "
                        + "AND (a.audience = e.category OR a.batch_id = e.batch_id)) "
                        + "OR EXISTS (SELECT 1 FROM batch_teachers bt JOIN batches tb ON tb.id = bt.batch_id "
                        + "WHERE bt.user_id = ? AND (a.audience = tb.category OR a.batch_id = tb.id))) "
                        + "ORDER BY a.published_at DESC LIMIT 20",
                has(auth, "ROLE_ADMIN"), me, me, me);
    }

    @PostMapping("/api/announcements")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> publish(@Valid @RequestBody Request r, Authentication auth) {
        long me = userId(auth);
        boolean batchPost = "BATCH".equals(r.audience());
        if (batchPost == (r.batchId() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a batch only for a batch notice");
        }
        if (!has(auth, "ROLE_ADMIN")) {
            Integer mine = jdbc.queryForObject(
                    "SELECT count(*) FROM batch_teachers WHERE user_id = ? AND batch_id = ?",
                    Integer.class, me, r.batchId());
            if (!has(auth, "ROLE_TEACHER") || !batchPost || mine == null || mine == 0) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot post to this audience");
            }
        }
        Long id = jdbc.queryForObject(
                "INSERT INTO announcements (title, message, audience, batch_id, created_by) "
                        + "VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class, r.title().trim(), r.message().trim(), r.audience(), r.batchId(), me);
        return Map.of("id", id);
    }

    private boolean has(Authentication auth, String role) {
        return auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }

    private long userId(Authentication auth) {
        return jdbc.queryForObject(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, auth.getName());
    }
}