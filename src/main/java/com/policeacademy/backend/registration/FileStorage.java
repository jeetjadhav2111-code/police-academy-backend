package com.policeacademy.backend.registration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class FileStorage {

    private static final Pattern KEY = Pattern.compile("^[0-9a-f\\-]{36}\\.(jpg|png|pdf)$");

    private final Path root;

    public FileStorage(@Value("${app.upload-dir}") String dir) throws IOException {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    /** Saves the file under a random name and returns that name, or null if no file was sent. */
    public String save(MultipartFile file, boolean allowPdf) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        try {
            byte[] head;
            try (InputStream in = file.getInputStream()) {
                head = in.readNBytes(8);
            }
            String ext = detect(head, allowPdf);
            if (ext == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported file type");
            }
            String key = UUID.randomUUID() + "." + ext;
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, root.resolve(key));
            }
            return key;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the file");
        }
    }

    public Resource load(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root) || !Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        return new FileSystemResource(path);
    }

    public static String contentType(String key) {
        if (key.endsWith(".png")) return "image/png";
        if (key.endsWith(".pdf")) return "application/pdf";
        return "image/jpeg";
    }

    // Checks the real first bytes of the file, not the name the student gave it.
    private static String detect(byte[] h, boolean allowPdf) {
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (h.length >= 4 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') {
            return "png";
        }
        if (allowPdf && h.length >= 4 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F') {
            return "pdf";
        }
        return null;
    }
}