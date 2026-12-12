package com.policeacademy.backend.registration;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
public class AdminFileController {

    private final JdbcTemplate jdbc;
    private final FileStorage storage;

    public AdminFileController(JdbcTemplate jdbc, FileStorage storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @GetMapping("/api/admin/registrations/{id}/files")
    public Map<String, Object> which(@PathVariable long id) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT (photo_key IS NOT NULL) AS photo, (receipt_key IS NOT NULL) AS receipt "
                        + "FROM existing_student_registrations WHERE id = ?", id);
        return row;
    }

    @GetMapping("/api/admin/registrations/{id}/files/{kind}")
    public ResponseEntity<Resource> file(@PathVariable long id, @PathVariable String kind) {
        String column;
        if ("photo".equals(kind)) {
            column = "photo_key";
        } else if ("receipt".equals(kind)) {
            column = "receipt_key";
        } else {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        List<String> keys = jdbc.queryForList(
                "SELECT " + column + " FROM existing_student_registrations WHERE id = ?", String.class, id);
        if (keys.isEmpty() || keys.get(0) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        String key = keys.get(0);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(FileStorage.contentType(key)))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + kind + "-" + id
                        + key.substring(key.lastIndexOf('.')) + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(storage.load(key));
    }
}
