package com.policeacademy.backend.enrollment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
public class AdminBatchController {

    public record CourseRequest(
            @NotBlank @Size(max = 150) String name,
            @NotNull @Pattern(regexp = "GROUND|TECHNICAL") String category) {
    }

    public record BatchRequest(
            @NotBlank @Size(max = 30) String name,
            @NotNull Long courseId,
            @NotNull LocalDate startDate,
            LocalDate endDate,
            @Min(1) int capacity) {
    }

    public record EnrollRequest(@NotNull Long studentId, @NotNull Long batchId) {
    }

    private final JdbcTemplate jdbc;

    public AdminBatchController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    @GetMapping("/api/admin/students")
    public List<Map<String, Object>> students() {
        return jdbc.queryForList(
                "SELECT id, full_name, mobile FROM students ORDER BY full_name");
    }

    @PostMapping("/api/admin/courses")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createCourse(@Valid @RequestBody CourseRequest r) {
        Long id = jdbc.queryForObject(
                "INSERT INTO courses (name, category) VALUES (?, ?) RETURNING id",
                Long.class, r.name().trim(), r.category());
        return Map.of("id", id);
    }

    @GetMapping("/api/admin/courses")
    public List<Map<String, Object>> courses() {
        return jdbc.queryForList("SELECT id, name, category FROM courses ORDER BY category, name");
    }

    @PostMapping("/api/admin/batches")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createBatch(@Valid @RequestBody BatchRequest r) {
        if (r.endDate() != null && r.endDate().isBefore(r.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date is before start date");
        }
        Integer course = jdbc.queryForObject(
                "SELECT count(*) FROM courses WHERE id = ?", Integer.class, r.courseId());
        if (course == null || course == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found");
        }
        try {
            Long id = jdbc.queryForObject(
                    "INSERT INTO batches (name, course_id, category, start_date, end_date, capacity) "
                            + "SELECT ?, c.id, c.category, ?, CAST(? AS DATE), ? FROM courses c WHERE c.id = ? "
                            + "RETURNING id",
                    Long.class, r.name().trim(), r.startDate(), r.endDate(), r.capacity(), r.courseId());
            return Map.of("id", id);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A batch with this name already exists");
        }
    }

    @GetMapping("/api/admin/batches")
    public List<Map<String, Object>> batches() {
        return jdbc.queryForList(
                "SELECT b.id, b.name, b.category, c.name AS course, b.start_date::text AS start_date, "
                        + "b.end_date::text AS end_date, b.capacity, b.status, "
                        + "(SELECT count(*) FROM enrollments e WHERE e.batch_id = b.id AND e.status = 'ACTIVE') AS enrolled "
                        + "FROM batches b JOIN courses c ON c.id = b.course_id ORDER BY b.category, b.name");
    }

    @PostMapping("/api/admin/enrollments")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> enroll(@Valid @RequestBody EnrollRequest r) {
        Integer student = jdbc.queryForObject(
                "SELECT count(*) FROM students WHERE id = ?", Integer.class, r.studentId());
        if (student == null || student == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        List<Map<String, Object>> batch = jdbc.queryForList(
                "SELECT capacity, status FROM batches WHERE id = ? FOR UPDATE", r.batchId());
        if (batch.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Batch not found");
        }
        if ("INACTIVE".equals(batch.get(0).get("status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Batch is inactive");
        }
        Integer enrolled = jdbc.queryForObject(
                "SELECT count(*) FROM enrollments WHERE batch_id = ? AND status = 'ACTIVE'",
                Integer.class, r.batchId());
        if (enrolled != null && enrolled >= (Integer) batch.get(0).get("capacity")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Batch is full");
        }
        try {
            Long id = jdbc.queryForObject(
                    "INSERT INTO enrollments (student_id, batch_id, category, start_date) "
                            + "SELECT ?, b.id, b.category, current_date FROM batches b WHERE b.id = ? "
                            + "RETURNING id",
                    Long.class, r.studentId(), r.batchId());
            return Map.of("id", id);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Student already has an active enrollment in this category");
        }
    }

    @GetMapping("/api/admin/students/{id}/enrollments")
    public List<Map<String, Object>> studentEnrollments(@PathVariable long id) {
        return jdbc.queryForList(
                "SELECT e.id, b.name AS batch, e.category, e.start_date::text AS start_date, e.status "
                        + "FROM enrollments e JOIN batches b ON b.id = e.batch_id "
                        + "WHERE e.student_id = ? ORDER BY e.id", id);
    }
}