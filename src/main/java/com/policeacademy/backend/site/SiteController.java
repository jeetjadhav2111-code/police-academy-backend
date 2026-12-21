package com.policeacademy.backend.site;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
public class SiteController {

    public record SyllabusRequest(
            @NotNull @Pattern(regexp = "GROUND|TECHNICAL") String course,
            @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 2000) String content,
            @NotNull @Min(0) @Max(1000) Integer sortOrder) {
    }

    private final JdbcTemplate jdbc;
    private final GalleryCloudinaryStorage cloudinary;

    public SiteController(JdbcTemplate jdbc, GalleryCloudinaryStorage cloudinary) {
        this.jdbc = jdbc;
        this.cloudinary = cloudinary;
    }

    @GetMapping("/api/public/syllabus")
    public List<Map<String, Object>> syllabus() {
        return jdbc.queryForList("SELECT id, course, title, content, sort_order "
                + "FROM syllabus_items ORDER BY course, sort_order, id");
    }

    @PostMapping("/api/admin/syllabus")
    public Map<String, Object> addSyllabus(@Valid @RequestBody SyllabusRequest r) {
        jdbc.update("INSERT INTO syllabus_items (course, title, content, sort_order) "
                + "VALUES (?, ?, ?, ?)", r.course(), r.title().trim(), r.content().trim(), r.sortOrder());
        return Map.of("status", "ADDED");
    }

    @PostMapping("/api/admin/syllabus/{id}/delete")
    public Map<String, Object> deleteSyllabus(@PathVariable long id) {
        if (jdbc.update("DELETE FROM syllabus_items WHERE id = ?", id) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Item not found");
        }
        return Map.of("status", "DELETED");
    }

    @GetMapping("/api/public/gallery")
    public List<Map<String, Object>> gallery() {
        return jdbc.queryForList("SELECT id, caption, image_url FROM gallery_photos "
                + "ORDER BY created_at DESC LIMIT 100");
    }

    @PostMapping("/api/admin/gallery")
    public Map<String, Object> upload(@RequestParam("file") MultipartFile file,
                                      @RequestParam(value = "caption", defaultValue = "") String caption)
            throws IOException {
        if (!cloudinary.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is not set up");
        }
        if (file.isEmpty() || file.getSize() > 3_000_000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo must be under 3 MB");
        }
        if (caption.length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Caption is too long");
        }
        byte[] data = file.getBytes();
        if (!isJpegOrPng(data)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only JPG or PNG photos are allowed");
        }
        GalleryCloudinaryStorage.UploadedImage result = cloudinary.upload(data);
        jdbc.update("INSERT INTO gallery_photos (caption, image_url, public_id) VALUES (?, ?, ?)",
                caption.trim(), result.imageUrl(), result.publicId());
        return Map.of("status", "UPLOADED");
    }

    @PostMapping("/api/admin/gallery/{id}/delete")
    public Map<String, Object> deletePhoto(@PathVariable long id) throws IOException {
        List<String> ids = jdbc.queryForList(
                "SELECT public_id FROM gallery_photos WHERE id = ?", String.class, id);
        if (ids.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found");
        }
        if (cloudinary.isConfigured()) {
            cloudinary.delete(ids.get(0));
        }
        jdbc.update("DELETE FROM gallery_photos WHERE id = ?", id);
        return Map.of("status", "DELETED");
    }

    // Checks the real file bytes, not the name or the type the browser claims
    private boolean isJpegOrPng(byte[] d) {
        boolean jpeg = d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF;
        boolean png = d.length > 4 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G';
        return jpeg || png;
    }
}
