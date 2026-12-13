package com.policeacademy.backend.registration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@RestController
public class RegistrationCorrectionController {

    private static final Logger log = LoggerFactory.getLogger(RegistrationCorrectionController.class);

    public record CorrectionRequest(@NotBlank String remarks) {
    }

    public record CorrectionSubmit(
            @NotBlank String token,
            @NotBlank String fullName,
            @NotNull LocalDate dateOfBirth,
            @NotBlank @Pattern(regexp = "\\d{10}") String mobile,
            @NotBlank @Email String email,
            @NotBlank String address,
            String previousStudentCode,
            @NotNull LocalDate originalAdmissionDate,
            @NotBlank @Pattern(regexp = "GROUND|TECHNICAL|BOTH") String admissionCategory,
            String previousCourse,
            String previousBatch,
            String enrollmentStatus,
            String guardianName,
            @NotBlank @Pattern(regexp = "\\d{10}") String emergencyContact,
            @AssertTrue boolean declarationAccepted) {
    }

    private final JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Autowired
    private com.policeacademy.backend.notification.MailService mail;
    private final FileStorage storage;

    public RegistrationCorrectionController(JdbcTemplate jdbc, FileStorage storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @PostMapping("/api/admin/registrations/{id}/request-correction")
    @Transactional
    public Map<String, Object> requestCorrection(@PathVariable long id,
                                                 @Valid @RequestBody CorrectionRequest request,
                                                 Authentication auth) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT status FROM existing_student_registrations WHERE id = ? FOR UPDATE", id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Registration not found");
        }
        String status = (String) rows.get(0).get("status");
        if (!"PENDING_VERIFICATION".equals(status) && !"CORRECTION_REQUESTED".equals(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration already decided");
        }

        jdbc.update("UPDATE existing_student_registrations SET status = 'CORRECTION_REQUESTED' WHERE id = ?", id);
        jdbc.update("UPDATE correction_tokens SET used_at = now() WHERE registration_id = ? AND used_at IS NULL", id);

        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO correction_tokens (registration_id, token_hash, expires_at) "
                + "VALUES (?, ?, now() + interval '7 days')", id, sha256(token));

        jdbc.update("INSERT INTO registration_status_history (registration_id, status, remarks, changed_by) "
                        + "VALUES (?, 'CORRECTION_REQUESTED', ?, (SELECT id FROM users WHERE lower(email) = lower(?)))",
                id, request.remarks(), auth.getName());

        String studentEmail = jdbc.queryForObject(
                "SELECT email FROM existing_student_registrations WHERE id = ?", String.class, id);
        mail.sendLink(studentEmail, "Please correct your registration",
                "The academy asked for a correction: " + request.remarks(),
                "/correction?token=" + token);
        return Map.of("registrationId", id, "status", "CORRECTION_REQUESTED");
    }

    @GetMapping("/api/public/corrections")
    public Map<String, Object> load(@RequestParam String token) {
        Map<String, Object> t = validToken(token, false);
        long regId = ((Number) t.get("registration_id")).longValue();

        Map<String, Object> reg = jdbc.queryForMap(
                "SELECT full_name AS \"fullName\", date_of_birth::text AS \"dateOfBirth\", mobile, email, address, "
                        + "previous_student_code AS \"previousStudentCode\", "
                        + "original_admission_date::text AS \"originalAdmissionDate\", "
                        + "admission_category AS \"admissionCategory\", previous_course AS \"previousCourse\", "
                        + "previous_batch AS \"previousBatch\", enrollment_status AS \"enrollmentStatus\", "
                        + "guardian_name AS \"guardianName\", emergency_contact AS \"emergencyContact\" "
                        + "FROM existing_student_registrations WHERE id = ?", regId);

        List<Map<String, Object>> notes = jdbc.queryForList(
                "SELECT remarks FROM registration_status_history "
                        + "WHERE registration_id = ? AND status = 'CORRECTION_REQUESTED' ORDER BY id DESC LIMIT 1",
                regId);

        Map<String, Object> result = new HashMap<>(reg);
        result.put("note", notes.isEmpty() ? "" : notes.get(0).get("remarks"));
        return result;
    }

    @PostMapping(path = "/api/public/corrections/submit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public Map<String, Object> submit(@Valid @RequestPart("data") CorrectionSubmit r,
                                      @RequestPart(value = "photo", required = false) MultipartFile photo,
                                      @RequestPart(value = "receipt", required = false) MultipartFile receipt) {
        Map<String, Object> t = validToken(r.token(), true);
        long tokenId = ((Number) t.get("id")).longValue();
        long regId = ((Number) t.get("registration_id")).longValue();

        // An empty file box returns null here, and COALESCE below then keeps the old file.
        String photoKey = storage.save(photo, false);
        String receiptKey = storage.save(receipt, true);

        int updated = jdbc.update(
                "UPDATE existing_student_registrations SET full_name = ?, date_of_birth = ?, mobile = ?, "
                        + "email = ?, address = ?, previous_student_code = ?, original_admission_date = ?, "
                        + "admission_category = ?, previous_course = ?, previous_batch = ?, enrollment_status = ?, "
                        + "guardian_name = ?, emergency_contact = ?, "
                        + "photo_key = COALESCE(?, photo_key), receipt_key = COALESCE(?, receipt_key), "
                        + "declaration_accepted = TRUE, "
                        + "status = 'PENDING_VERIFICATION' WHERE id = ? AND status = 'CORRECTION_REQUESTED'",
                r.fullName().trim(), r.dateOfBirth(), r.mobile(), r.email().trim(), r.address().trim(),
                blankToNull(r.previousStudentCode()), r.originalAdmissionDate(), r.admissionCategory(),
                blankToNull(r.previousCourse()), blankToNull(r.previousBatch()),
                blankToNull(r.enrollmentStatus()), blankToNull(r.guardianName()), r.emergencyContact(),
                photoKey, receiptKey, regId);
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration is not waiting for a correction");
        }

        jdbc.update("UPDATE correction_tokens SET used_at = now() WHERE id = ?", tokenId);
        jdbc.update("INSERT INTO registration_status_history (registration_id, status, remarks) "
                + "VALUES (?, 'PENDING_VERIFICATION', 'Corrected and resubmitted by the student')", regId);
        return Map.of("status", "PENDING_VERIFICATION");
    }

    private Map<String, Object> validToken(String token, boolean lock) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, registration_id FROM correction_tokens "
                        + "WHERE token_hash = ? AND used_at IS NULL AND expires_at > now()"
                        + (lock ? " FOR UPDATE" : ""),
                sha256(token));
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Link is invalid, used or expired");
        }
        return rows.get(0);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}