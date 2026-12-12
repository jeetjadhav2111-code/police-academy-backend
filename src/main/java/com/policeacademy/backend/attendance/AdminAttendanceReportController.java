package com.policeacademy.backend.attendance;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
public class AdminAttendanceReportController {

    private final JdbcTemplate jdbc;

    public AdminAttendanceReportController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/admin/reports/attendance")
    public List<Map<String, Object>> report(
            @RequestParam long batchId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return jdbc.queryForList(
                "SELECT st.id AS student_id, st.full_name, "
                        + "count(*) FILTER (WHERE r.status = 'PRESENT') AS present, "
                        + "count(*) FILTER (WHERE r.status = 'LATE') AS late, "
                        + "count(*) FILTER (WHERE r.status = 'ABSENT') AS absent, "
                        + "count(*) FILTER (WHERE r.status = 'LEAVE') AS leaves, "
                        + "round(100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE')) "
                        + "/ nullif(count(*) FILTER (WHERE r.status <> 'LEAVE'), 0), 1) AS percentage "
                        + "FROM attendance_records r "
                        + "JOIN attendance_sessions s ON s.id = r.session_id "
                        + "JOIN students st ON st.id = r.student_id "
                        + "WHERE s.batch_id = ? AND s.session_date BETWEEN ? AND ? "
                        + "GROUP BY st.id, st.full_name ORDER BY st.full_name",
                batchId, from, to);
    }
}