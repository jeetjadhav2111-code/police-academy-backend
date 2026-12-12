package com.policeacademy.backend.enrollment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
public class AdminEnrollmentChangeController {

    public record TransferRequest(@NotNull Long newBatchId) {
    }

    private final JdbcTemplate jdbc;

    public AdminEnrollmentChangeController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping("/api/admin/enrollments/{id}/remove")
    @Transactional
    public Map<String, Object> remove(@PathVariable long id) {
        Map<String, Object> enrollment = findActive(id);
        jdbc.update("UPDATE enrollments SET status = 'DISCONTINUED', end_date = current_date WHERE id = ?", id);
        return Map.of("id", id, "status", "DISCONTINUED", "studentId", enrollment.get("student_id"));
    }

    @PostMapping("/api/admin/enrollments/{id}/transfer")
    @Transactional
    public Map<String, Object> transfer(@PathVariable long id, @Valid @RequestBody TransferRequest request) {
        Map<String, Object> old = findActive(id);

        List<Map<String, Object>> batch = jdbc.queryForList(
                "SELECT category, capacity, status FROM batches WHERE id = ? FOR UPDATE", request.newBatchId());
        if (batch.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Batch not found");
        }
        if (!batch.get(0).get("category").equals(old.get("category"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The new batch must be in the same category");
        }
        if (request.newBatchId().equals(old.get("batch_id"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student is already in this batch");
        }
        if ("INACTIVE".equals(batch.get(0).get("status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Batch is inactive");
        }
        Integer enrolled = jdbc.queryForObject(
                "SELECT count(*) FROM enrollments WHERE batch_id = ? AND status = 'ACTIVE'",
                Integer.class, request.newBatchId());
        if (enrolled != null && enrolled >= (Integer) batch.get(0).get("capacity")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Batch is full");
        }

        jdbc.update("UPDATE enrollments SET status = 'TRANSFERRED', end_date = current_date WHERE id = ?", id);
        Long newId = jdbc.queryForObject(
                "INSERT INTO enrollments (student_id, batch_id, category, start_date) "
                        + "VALUES (?, ?, ?, current_date) RETURNING id",
                Long.class, old.get("student_id"), request.newBatchId(), old.get("category"));
        return Map.of("oldEnrollmentId", id, "newEnrollmentId", newId);
    }

    private Map<String, Object> findActive(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT student_id, batch_id, category, status FROM enrollments WHERE id = ? FOR UPDATE", id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Enrollment not found");
        }
        if (!"ACTIVE".equals(rows.get(0).get("status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Enrollment is no longer active");
        }
        return rows.get(0);
    }
}