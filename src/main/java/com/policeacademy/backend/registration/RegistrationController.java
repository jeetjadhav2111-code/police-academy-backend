package com.policeacademy.backend.registration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

@RestController
public class RegistrationController {

    public record Request(
            @NotBlank @Size(max = 150) String fullName,
            @NotNull @Past LocalDate dateOfBirth,
            @NotNull @Pattern(regexp = "\\d{10}") String mobile,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank String address,
            @Size(max = 30) String previousStudentCode,
            @NotNull @PastOrPresent LocalDate originalAdmissionDate,
            @NotNull @Pattern(regexp = "GROUND|TECHNICAL|BOTH") String admissionCategory,
            @Size(max = 150) String previousCourse,
            @Size(max = 30) String previousBatch,
            @Size(max = 30) String enrollmentStatus,
            @Size(max = 150) String guardianName,
            @NotNull @Pattern(regexp = "\\d{10}") String emergencyContact,
            @AssertTrue boolean declarationAccepted) {
    }

    private final RegistrationRepository repository;
    private final JdbcTemplate jdbc;
    private final FileStorage storage;

    public RegistrationController(RegistrationRepository repository, JdbcTemplate jdbc, FileStorage storage) {
        this.repository = repository;
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @PostMapping(path = "/api/registrations/existing", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@Valid @RequestPart("data") Request request,
                                        @RequestPart(value = "photo", required = false) MultipartFile photo,
                                        @RequestPart(value = "receipt", required = false) MultipartFile receipt) {
        String pending = "PENDING_VERIFICATION";

        if (repository.existsByFullNameIgnoreCaseAndDateOfBirthAndMobileAndStatus(
                request.fullName().trim(), request.dateOfBirth(), request.mobile(), pending)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already submitted");
        }

        String photoKey = storage.save(photo, false);
        String receiptKey = storage.save(receipt, true);

        Registration r = new Registration();
        r.fullName = request.fullName().trim();
        r.dateOfBirth = request.dateOfBirth();
        r.mobile = request.mobile();
        r.email = request.email();
        r.address = request.address();
        r.previousStudentCode = request.previousStudentCode();
        r.originalAdmissionDate = request.originalAdmissionDate();
        r.admissionCategory = request.admissionCategory();
        r.previousCourse = request.previousCourse();
        r.previousBatch = request.previousBatch();
        r.enrollmentStatus = request.enrollmentStatus();
        r.guardianName = request.guardianName();
        r.emergencyContact = request.emergencyContact();
        r.declarationAccepted = true;
        r.status = pending;
        r.submittedAt = Instant.now();
        repository.save(r);

        if (photoKey != null || receiptKey != null) {
            jdbc.update("UPDATE existing_student_registrations "
                    + "SET photo_key = COALESCE(?, photo_key), receipt_key = COALESCE(?, receipt_key) "
                    + "WHERE id = ?", photoKey, receiptKey, r.id);
        }

        return Map.of("id", r.id, "status", r.status);
    }
}