package com.policeacademy.backend.inquiry;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
public class InquiryController {

    public record InquiryRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Pattern(regexp = "\\d{10}") String phone,
            @Email @Size(max = 255) String email,
            @NotNull @Min(1) @Max(120) Integer age,
            @NotBlank @Size(max = 150) String city,
            @NotBlank @Size(max = 150) String courseInterest,
            @Size(max = 500) String message,
            String website) {
    }

    public record StatusUpdateRequest(@NotNull Inquiry.Status status) {
    }

    public record InquiryPage(List<Inquiry> content, int page, int size,
                              long totalElements, int totalPages) {
    }

    // Compatibility request types for the existing inquiry URLs.
    public record LegacyInquiryRequest(
            @NotBlank @Size(max = 150) String name,
            @NotNull @Pattern(regexp = "\\d{10}") String mobile,
            @Email @Size(max = 255) String email,
            @NotNull @Pattern(regexp = "GROUND|TECHNICAL|BOTH") String course,
            @Size(max = 1000) String message) {
    }

    public record LegacyFollowUpRequest(
            @NotNull @Pattern(regexp = "NEW|CONTACTED|CONVERTED|CLOSED") String status,
            @Size(max = 1000) String remarks) {
    }

    private final InquiryRepository inquiries;
    private final JdbcTemplate jdbc;

    public InquiryController(InquiryRepository inquiries, JdbcTemplate jdbc) {
        this.inquiries = inquiries;
        this.jdbc = jdbc;
    }

    @PostMapping("/api/inquiries")
    public Map<String, Object> submit(@Valid @RequestBody InquiryRequest request) {
        if (request.website() != null && !request.website().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inquiry rejected");
        }

        Inquiry inquiry = inquiries.save(new Inquiry(
                request.fullName().trim(), request.phone(), request.email(), request.age(),
                request.city().trim(), request.courseInterest().trim(), request.message()));
        return Map.of("id", inquiry.getId(), "status", "RECEIVED");
    }

    @GetMapping("/api/inquiries")
    public InquiryPage list(@RequestParam(defaultValue = "0") int page,
                            @RequestParam(defaultValue = "20") int size,
                            @RequestParam(required = false) Inquiry.Status status) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be non-negative and size must be between 1 and 100");
        }
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Inquiry> results = status == null
                ? inquiries.findAll(pageable)
                : inquiries.findAllByStatus(status, pageable);
        return new InquiryPage(results.getContent(), results.getNumber(), results.getSize(),
                results.getTotalElements(), results.getTotalPages());
    }

    @PatchMapping("/api/inquiries/{id}/status")
    public Inquiry updateStatus(@PathVariable long id,
                                @Valid @RequestBody StatusUpdateRequest request) {
        Inquiry inquiry = inquiries.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inquiry not found"));
        inquiry.setStatus(request.status());
        return inquiries.save(inquiry);
    }

    @DeleteMapping("/api/inquiries/{id}")
    public void delete(@PathVariable long id) {
        Inquiry inquiry = inquiries.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inquiry not found"));
        inquiries.delete(inquiry);
    }

    @PostMapping("/api/public/inquiries")
    public Map<String, Object> submitLegacy(@Valid @RequestBody LegacyInquiryRequest request) {
        Integer recent = jdbc.queryForObject(
                "SELECT count(*) FROM inquiries WHERE phone = ? "
                        + "AND created_at > now() - interval '10 minutes'",
                Integer.class, request.mobile());
        if (recent != null && recent == 0) {
            jdbc.update("INSERT INTO inquiries (full_name, phone, email, course_interest, message) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    request.name().trim(), request.mobile(), request.email(), request.course(), request.message());
        }
        return Map.of("status", "RECEIVED");
    }

    @GetMapping("/api/admin/inquiries")
    public List<Map<String, Object>> listLegacy() {
        return jdbc.queryForList(
                "SELECT id, full_name AS name, phone AS mobile, email, course_interest AS course, "
                        + "message, status, remarks, created_at::date::text AS date FROM inquiries "
                        + "ORDER BY created_at DESC LIMIT 100");
    }

    @PostMapping("/api/admin/inquiries/{id}")
    public Map<String, Object> followUpLegacy(@PathVariable long id,
                                              @Valid @RequestBody LegacyFollowUpRequest request) {
        String status = "CONVERTED".equals(request.status()) ? "CONTACTED" : request.status();
        if (jdbc.update("UPDATE inquiries SET status = ?, remarks = ? WHERE id = ?",
                status, request.remarks(), id) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Inquiry not found");
        }
        return Map.of("status", request.status());
    }
}
