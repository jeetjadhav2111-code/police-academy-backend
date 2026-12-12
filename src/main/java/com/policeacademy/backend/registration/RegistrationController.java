package com.policeacademy.backend.registration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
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

    public RegistrationController(RegistrationRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/api/registrations/existing")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@Valid @RequestBody Request request) {
        String pending = "PENDING_VERIFICATION";

        if (repository.existsByFullNameIgnoreCaseAndDateOfBirthAndMobileAndStatus(
                request.fullName().trim(), request.dateOfBirth(), request.mobile(), pending)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already submitted");
        }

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

        return Map.of("id", r.id, "status", r.status);
    }
}