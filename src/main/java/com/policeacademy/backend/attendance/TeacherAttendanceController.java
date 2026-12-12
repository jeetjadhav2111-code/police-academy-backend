package com.policeacademy.backend.attendance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
public class TeacherAttendanceController {

    public record Entry(
            @NotNull Long studentId,
            @NotNull @Pattern(regexp = "PRESENT|ABSENT|LATE|LEAVE") String status) {
    }

    public record SubmitRequest(
            @NotNull Long batchId,
            @NotNull @PastOrPresent LocalDate date,
            @NotBlank @Size(max = 30) String sessionName,
            @NotEmpty List<@Valid Entry> records) {
    }

    public record CorrectionRequest(
            @NotNull @Pattern(regexp = "PRESENT|ABSENT|LATE|LEAVE") String status,
            @NotBlank String reason) {
    }

    private final JdbcTemplate jdbc;

    public TeacherAttendanceController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/teacher/batches")
    public List<Map<String, Object>> myBatches(Authentication auth) {
        return jdbc.queryForList(
                "SELECT b.id, b.name, b.category FROM batches b "
                        + "JOIN batch_teachers bt ON bt.batch_id = b.id "
                        + "WHERE bt.user_id = ? ORDER BY b.category, b.name",
                userId(auth));
    }

    @GetMapping("/api/teacher/batches/{batchId}/students")
    public List<Map<String, Object>> students(
            @PathVariable long batchId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication auth) {
        requireAssigned(batchId, userId(auth));
        return jdbc.queryForList(
                "SELECT s.id, s.student_code, s.full_name FROM enrollments e "
                        + "JOIN students s ON s.id = e.student_id "
                        + "WHERE e.batch_id = ? AND e.start_date <= ? "
                        + "AND (e.end_date IS NULL OR e.end_date >= ?) "
                        + "ORDER BY s.full_name",
                batchId, date, date);
    }

    @PostMapping("/api/teacher/attendance")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> submit(@Valid @RequestBody SubmitRequest request, Authentication auth) {
        long teacherId = userId(auth);
        requireAssigned(request.batchId(), teacherId);

        List<Long> eligible = jdbc.queryForList(
                "SELECT e.student_id FROM enrollments e "
                        + "WHERE e.batch_id = ? AND e.start_date <= ? "
                        + "AND (e.end_date IS NULL OR e.end_date >= ?)",
                Long.class, request.batchId(), request.date(), request.date());

        Set<Long> submitted = new HashSet<>();
        for (Entry entry : request.records()) {
            if (!eligible.contains(entry.studentId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Student " + entry.studentId() + " is not enrolled in this batch on that date");
            }
            if (!submitted.add(entry.studentId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Student " + entry.studentId() + " is listed twice");
            }
        }
        if (submitted.size() != eligible.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Mark every enrolled student before submitting");
        }

        Long sessionId;
        try {
            sessionId = jdbc.queryForObject(
                    "INSERT INTO attendance_sessions (batch_id, session_date, session_name, submitted_by) "
                            + "VALUES (?, ?, ?, ?) RETURNING id",
                    Long.class, request.batchId(), request.date(), request.sessionName().trim(), teacherId);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Attendance already submitted for this batch, date and session");
        }
        for (Entry entry : request.records()) {
            jdbc.update("INSERT INTO attendance_records (session_id, student_id, status) VALUES (?, ?, ?)",
                    sessionId, entry.studentId(), entry.status());
        }
        List<Map<String, Object>> saved = jdbc.queryForList(
                "SELECT id, student_id, status FROM attendance_records WHERE session_id = ? ORDER BY id",
                sessionId);
        return Map.of("sessionId", sessionId, "records", saved);
    }

    @PatchMapping("/api/teacher/attendance/{recordId}")
    @Transactional
    public Map<String, Object> correct(@PathVariable long recordId,
                                       @Valid @RequestBody CorrectionRequest request,
                                       Authentication auth) {
        long teacherId = userId(auth);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT r.status, s.batch_id FROM attendance_records r "
                        + "JOIN attendance_sessions s ON s.id = r.session_id WHERE r.id = ?",
                recordId);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
        }
        requireAssigned((Long) rows.get(0).get("batch_id"), teacherId);

        String oldStatus = (String) rows.get(0).get("status");
        if (oldStatus.equals(request.status())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status is already " + oldStatus);
        }
        jdbc.update("UPDATE attendance_records SET status = ? WHERE id = ?", request.status(), recordId);
        jdbc.update("INSERT INTO attendance_audit (record_id, old_status, new_status, changed_by, reason) "
                + "VALUES (?, ?, ?, ?, ?)", recordId, oldStatus, request.status(), teacherId, request.reason());
        return Map.of("recordId", recordId, "oldStatus", oldStatus, "newStatus", request.status());
    }

    private long userId(Authentication auth) {
        Long id = jdbc.queryForObject(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, auth.getName());
        return id;
    }

    private void requireAssigned(long batchId, long userId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM batch_teachers WHERE batch_id = ? AND user_id = ?",
                Integer.class, batchId, userId);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not assigned to this batch");
        }
    }
}