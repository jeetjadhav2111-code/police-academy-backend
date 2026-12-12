package com.policeacademy.backend.registration;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class AdminRegistrationController {

    private final JdbcTemplate jdbc;

    public AdminRegistrationController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/admin/registrations")
    public List<Map<String, Object>> list(
            @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "") String search) {

        String like = "%" + search.trim().toLowerCase() + "%";

        return jdbc.queryForList(
                "SELECT id, full_name, mobile, email, admission_category, "
                        + "original_admission_date::text AS original_admission_date, status, submitted_at "
                        + "FROM existing_student_registrations "
                        + "WHERE (? = '' OR status = ?) "
                        + "AND (? = '' OR lower(full_name) LIKE ? OR mobile LIKE ? OR lower(email) LIKE ?) "
                        + "ORDER BY submitted_at DESC",
                status, status, search.trim(), like, like, like);
    }
}