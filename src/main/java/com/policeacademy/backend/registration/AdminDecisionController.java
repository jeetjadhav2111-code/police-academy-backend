package com.policeacademy.backend.registration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
public class AdminDecisionController {

    public record ApproveRequest(Long studentId, String remarks) {
    }

    public record RejectRequest(@NotBlank String remarks) {
    }

    private final JdbcTemplate jdbc;

    public AdminDecisionController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/admin/registrations/{id}/matches")
    public List<Map<String, Object>> matches(@PathVariable long id) {
        Map<String, Object> reg = find(id);
        return jdbc.queryForList(
                "SELECT id, student_code, full_name, date_of_birth::text AS date_of_birth, mobile, email "
                        + "FROM students "
                        + "WHERE (student_code IS NOT NULL AND student_code = ?) "
                        + "OR mobile = ? "
                        + "OR (email IS NOT NULL AND lower(email) = lower(?)) "
                        + "OR (lower(full_name) = lower(?) AND date_of_birth = ?)",
                reg.get("previous_student_code"), reg.get("mobile"), reg.get("email"),
                reg.get("full_name"), reg.get("date_of_birth"));
    }

    @PostMapping("/api/admin/registrations/{id}/approve")
    @Transactional
    public Map<String, Object> approve(@PathVariable long id,
                                       @RequestBody ApproveRequest request,
                                       Authentication auth) {
        Map<String, Object> reg = findPending(id);
        Long studentId = request.studentId();

        if (studentId == null) {
            String code = (String) reg.get("previous_student_code");
            if (code != null && !code.isBlank()) {
                Integer taken = jdbc.queryForObject(
                        "SELECT count(*) FROM students WHERE student_code = ?", Integer.class, code);
                if (taken != null && taken > 0) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "A student with this ID already exists. Link to it instead.");
                }
            }
            studentId = jdbc.queryForObject(
                    "INSERT INTO students (student_code, full_name, date_of_birth, mobile, email, "
                            + "address, guardian_name, emergency_contact, original_admission_date) "
                            + "VALUES (NULLIF(?, ''), ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                    Long.class,
                    code == null ? "" : code.trim(),
                    reg.get("full_name"), reg.get("date_of_birth"), reg.get("mobile"),
                    reg.get("email"), reg.get("address"), reg.get("guardian_name"),
                    reg.get("emergency_contact"), reg.get("original_admission_date"));
        } else {
            Integer exists = jdbc.queryForObject(
                    "SELECT count(*) FROM students WHERE id = ?", Integer.class, studentId);
            if (exists == null || exists == 0) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
            }
        }

        jdbc.update("UPDATE existing_student_registrations SET status = 'APPROVED', student_id = ? WHERE id = ?",
                studentId, id);
        addHistory(id, "APPROVED", request.remarks(), auth);
        return Map.of("registrationId", id, "status", "APPROVED", "studentId", studentId);
    }

    @PostMapping("/api/admin/registrations/{id}/reject")
    @Transactional
    public Map<String, Object> reject(@PathVariable long id,
                                      @Valid @RequestBody RejectRequest request,
                                      Authentication auth) {
        findPending(id);
        jdbc.update("UPDATE existing_student_registrations SET status = 'REJECTED' WHERE id = ?", id);
        addHistory(id, "REJECTED", request.remarks(), auth);
        return Map.of("registrationId", id, "status", "REJECTED");
    }

    private Map<String, Object> find(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM existing_student_registrations WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Registration not found");
        }
        return rows.get(0);
    }

    private Map<String, Object> findPending(long id) {
        Map<String, Object> reg = find(id);
        if (!"PENDING_VERIFICATION".equals(reg.get("status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration already decided");
        }
        return reg;
    }

    private void addHistory(long id, String status, String remarks, Authentication auth) {
        jdbc.update(
                "INSERT INTO registration_status_history (registration_id, status, remarks, changed_by) "
                        + "VALUES (?, ?, ?, (SELECT id FROM users WHERE lower(email) = lower(?)))",
                id, status, remarks, auth.getName());
    }
}