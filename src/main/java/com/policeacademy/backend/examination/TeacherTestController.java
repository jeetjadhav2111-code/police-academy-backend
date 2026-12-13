package com.policeacademy.backend.examination;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
public class TeacherTestController {

    public record TestRequest(@NotNull Long batchId,
                              @NotBlank @Size(max = 150) String name,
                              @NotBlank @Size(max = 100) String subject,
                              @NotNull LocalDate testDate,
                              @NotNull @Positive @Digits(integer = 4, fraction = 2) BigDecimal maxMarks,
                              @NotNull @PositiveOrZero @Digits(integer = 4, fraction = 2) BigDecimal passingMarks,
                              @Size(max = 1000) String instructions) {
    }

    public record Mark(@NotNull Long studentId,
                       @NotNull @PositiveOrZero @Digits(integer = 4, fraction = 2) BigDecimal marks) {
    }

    public record MarksRequest(@NotEmpty List<@Valid Mark> records, String reason) {
    }

    private final JdbcTemplate jdbc;

    public TeacherTestController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/teacher/tests")
    public List<Map<String, Object>> tests(Authentication auth) {
        return jdbc.queryForList(
                "SELECT t.id, t.name, t.subject, t.test_date::text AS test_date, t.max_marks, "
                        + "t.passing_marks, t.status, b.name AS batch FROM technical_tests t "
                        + "JOIN batches b ON b.id = t.batch_id "
                        + "JOIN batch_teachers bt ON bt.batch_id = t.batch_id "
                        + "WHERE bt.user_id = ? ORDER BY t.test_date DESC, t.id DESC",
                userId(auth));
    }

    @PostMapping("/api/teacher/tests")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@Valid @RequestBody TestRequest r, Authentication auth) {
        long teacherId = userId(auth);
        requireTechnicalBatch(r.batchId(), teacherId);
        if (r.passingMarks().compareTo(r.maxMarks()) > 0) {
            throw bad("Passing marks cannot exceed maximum marks");
        }
        Long id = jdbc.queryForObject(
                "INSERT INTO technical_tests (batch_id, name, subject, test_date, max_marks, "
                        + "passing_marks, instructions, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class, r.batchId(), r.name().trim(), r.subject().trim(), r.testDate(),
                r.maxMarks(), r.passingMarks(), r.instructions(), teacherId);
        return Map.of("id", id);
    }

    @GetMapping("/api/teacher/tests/{id}/marks")
    public List<Map<String, Object>> marks(@PathVariable long id, Authentication auth) {
        Map<String, Object> test = findTest(id, userId(auth));
        return jdbc.queryForList(
                "SELECT s.id AS student_id, s.full_name, m.marks FROM enrollments e "
                        + "JOIN students s ON s.id = e.student_id "
                        + "LEFT JOIN test_marks m ON m.student_id = s.id AND m.test_id = ? "
                        + "WHERE e.batch_id = ? AND e.start_date <= ? "
                        + "AND (e.end_date IS NULL OR e.end_date >= ?) ORDER BY s.full_name",
                id, test.get("batch_id"), test.get("test_date"), test.get("test_date"));
    }

    @PostMapping("/api/teacher/tests/{id}/marks")
    @Transactional
    public Map<String, Object> save(@PathVariable long id, @Valid @RequestBody MarksRequest r,
                                    Authentication auth) {
        long teacherId = userId(auth);
        Map<String, Object> test = findTest(id, teacherId);
        boolean published = "PUBLISHED".equals(test.get("status"));
        BigDecimal max = (BigDecimal) test.get("max_marks");
        List<Long> eligible = jdbc.queryForList(
                "SELECT student_id FROM enrollments WHERE batch_id = ? AND start_date <= ? "
                        + "AND (end_date IS NULL OR end_date >= ?)",
                Long.class, test.get("batch_id"), test.get("test_date"), test.get("test_date"));

        for (Mark mark : r.records()) {
            if (!eligible.contains(mark.studentId())) {
                throw bad("Student is not in this batch on the test date");
            }
            if (mark.marks().compareTo(max) > 0) {
                throw bad("Marks cannot exceed " + max);
            }
            List<BigDecimal> old = jdbc.queryForList(
                    "SELECT marks FROM test_marks WHERE test_id = ? AND student_id = ?",
                    BigDecimal.class, id, mark.studentId());
            if (!old.isEmpty() && old.get(0).compareTo(mark.marks()) == 0) {
                continue;
            }
            if (published) {
                if (r.reason() == null || r.reason().isBlank()) {
                    throw bad("Give a reason to change published marks");
                }
                jdbc.update("INSERT INTO test_mark_audit (test_id, student_id, old_marks, new_marks, "
                                + "reason, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                        id, mark.studentId(), old.isEmpty() ? null : old.get(0), mark.marks(),
                        r.reason().trim(), teacherId);
            }
            jdbc.update("INSERT INTO test_marks (test_id, student_id, marks, evaluated_by) "
                            + "VALUES (?, ?, ?, ?) ON CONFLICT (test_id, student_id) DO UPDATE "
                            + "SET marks = EXCLUDED.marks, evaluated_by = EXCLUDED.evaluated_by, "
                            + "evaluated_at = now()",
                    id, mark.studentId(), mark.marks(), teacherId);
        }
        return Map.of("status", "SAVED");
    }

    @PostMapping("/api/teacher/tests/{id}/publish")
    public Map<String, Object> publish(@PathVariable long id, Authentication auth) {
        findTest(id, userId(auth));
        int changed = jdbc.update("UPDATE technical_tests SET status = 'PUBLISHED' WHERE id = ? "
                + "AND EXISTS (SELECT 1 FROM test_marks WHERE test_id = ?)", id, id);
        if (changed == 0) {
            throw bad("Enter marks before publishing");
        }
        return Map.of("status", "PUBLISHED");
    }

    private Map<String, Object> findTest(long testId, long teacherId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT batch_id, test_date, max_marks, status FROM technical_tests WHERE id = ?", testId);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Test not found");
        }
        requireTechnicalBatch((Long) rows.get(0).get("batch_id"), teacherId);
        return rows.get(0);
    }

    private void requireTechnicalBatch(long batchId, long teacherId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM batch_teachers bt JOIN batches b ON b.id = bt.batch_id "
                        + "WHERE bt.batch_id = ? AND bt.user_id = ? AND b.category = 'TECHNICAL'",
                Integer.class, batchId, teacherId);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your Technical batch");
        }
    }

    private long userId(Authentication auth) {
        return jdbc.queryForObject(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, auth.getName());
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}