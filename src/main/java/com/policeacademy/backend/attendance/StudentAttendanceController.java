package com.policeacademy.backend.attendance;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
public class StudentAttendanceController {

    private final JdbcTemplate jdbc;

    public StudentAttendanceController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/student/me/attendance")
    public Map<String, Object> mine(Authentication auth) {
        List<Long> ids = jdbc.queryForList(
                "SELECT s.id FROM students s JOIN users u ON u.id = s.user_id "
                        + "WHERE lower(u.email) = lower(?)",
                Long.class, auth.getName());
        if (ids.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No student profile for this account");
        }
        long studentId = ids.get(0);

        List<Map<String, Object>> summary = jdbc.queryForList(
                "SELECT b.category, "
                        + "count(*) FILTER (WHERE r.status IN ('PRESENT','LATE')) AS attended, "
                        + "count(*) FILTER (WHERE r.status = 'ABSENT') AS absent, "
                        + "count(*) FILTER (WHERE r.status = 'LEAVE') AS leaves, "
                        + "round(100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE')) "
                        + "/ nullif(count(*) FILTER (WHERE r.status <> 'LEAVE'), 0), 1) AS percentage "
                        + "FROM attendance_records r "
                        + "JOIN attendance_sessions s ON s.id = r.session_id "
                        + "JOIN batches b ON b.id = s.batch_id "
                        + "WHERE r.student_id = ? GROUP BY b.category ORDER BY b.category",
                studentId);

        List<Map<String, Object>> records = jdbc.queryForList(
                "SELECT s.session_date::text AS date, s.session_name, b.name AS batch, "
                        + "b.category, r.status "
                        + "FROM attendance_records r "
                        + "JOIN attendance_sessions s ON s.id = r.session_id "
                        + "JOIN batches b ON b.id = s.batch_id "
                        + "WHERE r.student_id = ? ORDER BY s.session_date DESC, s.id DESC",
                studentId);

        return Map.of("summary", summary, "records", records);
    }
}