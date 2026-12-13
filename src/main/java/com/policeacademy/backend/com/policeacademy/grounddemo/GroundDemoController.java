package com.policeacademy.backend.grounddemo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@RestController
public class GroundDemoController {

    public record DayRequest(@NotNull @Pattern(
            regexp = "MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY|SUNDAY") String weekday) {
    }

    public record DemoRequest(@NotNull Long batchId, @NotNull @FutureOrPresent LocalDate date,
                              @NotNull LocalTime startTime, @NotNull LocalTime endTime,
                              @NotNull Long trainerId, @NotBlank @Size(max = 150) String topic,
                              @Size(max = 1000) String instructions) {
    }

    public record Entry(@NotNull Long studentId, @NotNull Boolean participated,
                        @Size(max = 500) String remarks, @Size(max = 500) String feedback) {
    }

    public record ParticipationRequest(@NotEmpty List<@Valid Entry> records) {
    }

    private final JdbcTemplate jdbc;

    public GroundDemoController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/admin/demo-day")
    public Map<String, Object> day() {
        return jdbc.queryForMap("SELECT weekday FROM demo_settings WHERE id = 1");
    }

    @PostMapping("/api/admin/demo-day")
    public Map<String, Object> setDay(@Valid @RequestBody DayRequest r) {
        jdbc.update("UPDATE demo_settings SET weekday = ? WHERE id = 1", r.weekday());
        return Map.of("weekday", r.weekday());
    }

    @PostMapping("/api/admin/demos")
    public Map<String, Object> schedule(@Valid @RequestBody DemoRequest r) {
        String weekday = (String) day().get("weekday");
        if (!r.date().getDayOfWeek().name().equals(weekday)) {
            throw error(HttpStatus.BAD_REQUEST, "Demos are held on " + weekday);
        }
        if (!r.endTime().isAfter(r.startTime())) {
            throw error(HttpStatus.BAD_REQUEST, "End time must be after start time");
        }
        requireAssigned(r.batchId(), r.trainerId());
        try {
            jdbc.update("INSERT INTO ground_demos (batch_id, demo_date, start_time, end_time, "
                            + "trainer_id, topic, instructions) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    r.batchId(), r.date(), r.startTime(), r.endTime(), r.trainerId(),
                    r.topic().trim(), r.instructions());
        } catch (DuplicateKeyException e) {
            throw error(HttpStatus.CONFLICT, "This batch already has a demo on that date");
        }
        return Map.of("status", "SCHEDULED");
    }

    @PostMapping("/api/admin/demos/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable long id) {
        if (jdbc.update("UPDATE ground_demos SET status = 'CANCELLED' "
                + "WHERE id = ? AND status = 'SCHEDULED'", id) == 0) {
            throw error(HttpStatus.CONFLICT, "Only a scheduled demo can be cancelled");
        }
        return Map.of("status", "CANCELLED");
    }

    @GetMapping("/api/demos")
    public List<Map<String, Object>> demos(Authentication auth) {
        long me = userId(auth);
        boolean admin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return jdbc.queryForList(
                "SELECT d.id, d.demo_date::text AS date, to_char(d.start_time, 'HH24:MI') AS start, "
                        + "to_char(d.end_time, 'HH24:MI') AS finish, d.topic, d.instructions, d.status, "
                        + "b.name AS batch, p.participated, p.feedback FROM ground_demos d "
                        + "JOIN batches b ON b.id = d.batch_id "
                        + "LEFT JOIN demo_participation p ON p.demo_id = d.id "
                        + "AND p.student_id = (SELECT id FROM students WHERE user_id = ?) "
                        + "WHERE ? OR d.trainer_id = ? OR p.id IS NOT NULL "
                        + "OR EXISTS (SELECT 1 FROM enrollments e JOIN students s ON s.id = e.student_id "
                        + "WHERE e.batch_id = d.batch_id AND e.status = 'ACTIVE' AND s.user_id = ?) "
                        + "ORDER BY d.demo_date DESC, d.start_time LIMIT 50",
                me, admin, me, me);
    }

    @GetMapping("/api/teacher/demos/{id}/students")
    public List<Map<String, Object>> students(@PathVariable long id, Authentication auth) {
        Map<String, Object> demo = myDemo(id, auth);
        return jdbc.queryForList(
                "SELECT s.id AS student_id, s.full_name, p.participated, p.remarks, p.feedback "
                        + "FROM enrollments e JOIN students s ON s.id = e.student_id "
                        + "LEFT JOIN demo_participation p ON p.student_id = s.id AND p.demo_id = ? "
                        + "WHERE e.batch_id = ? AND e.start_date <= ? "
                        + "AND (e.end_date IS NULL OR e.end_date >= ?) ORDER BY s.full_name",
                id, demo.get("batch_id"), demo.get("demo_date"), demo.get("demo_date"));
    }

    @PostMapping("/api/teacher/demos/{id}/participation")
    @Transactional
    public Map<String, Object> record(@PathVariable long id,
                                      @Valid @RequestBody ParticipationRequest r,
                                      Authentication auth) {
        LocalDate date = ((java.sql.Date) myDemo(id, auth).get("demo_date")).toLocalDate();
        if (date.isAfter(LocalDate.now(ZoneId.of("Asia/Kolkata")))) {
            throw error(HttpStatus.BAD_REQUEST, "This demo has not happened yet");
        }
        List<Long> eligible = students(id, auth).stream()
                .map(s -> ((Number) s.get("student_id")).longValue()).toList();
        for (Entry e : r.records()) {
            if (!eligible.contains(e.studentId())) {
                throw error(HttpStatus.BAD_REQUEST, "Student is not in this batch");
            }
            jdbc.update("INSERT INTO demo_participation (demo_id, student_id, participated, remarks, "
                            + "feedback) VALUES (?, ?, ?, ?, ?) ON CONFLICT (demo_id, student_id) "
                            + "DO UPDATE SET participated = EXCLUDED.participated, "
                            + "remarks = EXCLUDED.remarks, feedback = EXCLUDED.feedback",
                    id, e.studentId(), e.participated(), e.remarks(), e.feedback());
        }
        jdbc.update("UPDATE ground_demos SET status = 'COMPLETED' WHERE id = ?", id);
        return Map.of("status", "SAVED");
    }

    private Map<String, Object> myDemo(long id, Authentication auth) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT batch_id, demo_date FROM ground_demos "
                        + "WHERE id = ? AND trainer_id = ? AND status <> 'CANCELLED'",
                id, userId(auth));
        if (rows.isEmpty()) {
            throw error(HttpStatus.FORBIDDEN, "This is not your demo");
        }
        requireAssigned((Long) rows.get(0).get("batch_id"), userId(auth));
        return rows.get(0);
    }

    private void requireAssigned(long batchId, long teacherId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM batch_teachers bt JOIN batches b ON b.id = bt.batch_id "
                        + "WHERE bt.batch_id = ? AND bt.user_id = ? AND b.category = 'GROUND'",
                Integer.class, batchId, teacherId);
        if (count == null || count == 0) {
            throw error(HttpStatus.FORBIDDEN, "Trainer is not assigned to this Ground batch");
        }
    }

    private long userId(Authentication auth) {
        return jdbc.queryForObject(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, auth.getName());
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}