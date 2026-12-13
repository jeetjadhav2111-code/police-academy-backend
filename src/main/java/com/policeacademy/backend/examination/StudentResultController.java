package com.policeacademy.backend.examination;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class StudentResultController {

    private final JdbcTemplate jdbc;

    public StudentResultController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/student/me/results")
    public List<Map<String, Object>> results(Authentication auth) {
        return jdbc.queryForList(
                "SELECT t.id, t.name, t.subject, t.test_date::text AS test_date, "
                        + "m.marks, t.max_marks, t.passing_marks, "
                        + "m.marks >= t.passing_marks AS passed "
                        + "FROM test_marks m "
                        + "JOIN technical_tests t ON t.id = m.test_id "
                        + "JOIN students s ON s.id = m.student_id "
                        + "JOIN users u ON u.id = s.user_id "
                        + "WHERE lower(u.email) = lower(?) AND t.status = 'PUBLISHED' "
                        + "ORDER BY t.test_date, t.id",
                auth.getName());
    }
}