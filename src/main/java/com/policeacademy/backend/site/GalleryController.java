package com.policeacademy.backend.site;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/gallery")
public class GalleryController {

    private static final long MAX_IMAGE_BYTES = 50L * 1024 * 1024;
    private static final long MAX_VIDEO_BYTES = 120L * 1024 * 1024;

    private enum Format {
        JPG, PNG, WEBP, MP4, WEBM
    }

    public record CaptionRequest(
            @NotNull @Size(max = 150) String captionEn,
            @NotNull @Size(max = 150) String captionMr) {
    }

    private final GalleryPhotoRepository photos;
    private final GalleryCloudinaryStorage cloudinary;

    public GalleryController(GalleryPhotoRepository photos, GalleryCloudinaryStorage cloudinary) {
        this.photos = photos;
        this.cloudinary = cloudinary;
    }

    @GetMapping
    public List<GalleryPhoto> list() {
        return photos.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public GalleryPhoto upload(@RequestParam(value = "image", required = false) MultipartFile image,
                               @RequestParam(value = "file", required = false) MultipartFile file,
                               @RequestParam(defaultValue = "") String captionEn,
                               @RequestParam(defaultValue = "") String captionMr) throws IOException {
        MultipartFile upload = image != null && !image.isEmpty() ? image : file;
        if (upload == null || upload.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An image or video file is required");
        }

        Format format = formatFor(upload.getOriginalFilename());
        boolean video = format == Format.MP4 || format == Format.WEBM;
        long maxSize = video ? MAX_VIDEO_BYTES : MAX_IMAGE_BYTES;
        if (upload.getSize() > maxSize) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    video ? "Videos must be 120 MB or smaller" : "Images must be 50 MB or smaller");
        }
        validateCaptions(captionEn, captionMr);

        byte[] content = upload.getBytes();
        if (!isAllowedFormat(content, format)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only JPG, PNG, WEBP, MP4, or WEBM files are allowed");
        }
        ensureCloudinaryConfigured();

        GalleryCloudinaryStorage.UploadedImage uploaded = video
                ? cloudinary.uploadVideo(content)
                : cloudinary.upload(content);
        try {
            return photos.save(new GalleryPhoto(uploaded.imageUrl(), uploaded.publicId(),
                    captionEn.trim(), captionMr.trim()));
        } catch (RuntimeException saveFailure) {
            try {
                cloudinary.delete(uploaded.publicId(), video ? "video" : "image");
            } catch (IOException cleanupFailure) {
                saveFailure.addSuppressed(cleanupFailure);
            }
            throw saveFailure;
        }
    }

    @PutMapping("/{id}")
    public GalleryPhoto updateCaptions(@PathVariable long id,
                                       @Valid @RequestBody CaptionRequest request) {
        GalleryPhoto photo = photos.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        photo.setCaptionEn(request.captionEn().trim());
        photo.setCaptionMr(request.captionMr().trim());
        return photos.save(photo);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) throws IOException {
        GalleryPhoto photo = photos.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        ensureCloudinaryConfigured();
        String resourceType = photo.getImageUrl().contains("/video/upload/") ? "video" : "image";
        cloudinary.delete(photo.getPublicId(), resourceType);
        photos.delete(photo);
        return ResponseEntity.noContent().build();
    }

    private Format formatFor(String originalFilename) {
        if (originalFilename == null) {
            throw unsupportedFormat();
        }
        String normalized = originalFilename.replace('\\', '/');
        int dot = normalized.lastIndexOf('.');
        String extension = dot < 0 ? "" : normalized.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "jpg", "jpeg" -> Format.JPG;
            case "png" -> Format.PNG;
            case "webp" -> Format.WEBP;
            case "mp4" -> Format.MP4;
            case "webm" -> Format.WEBM;
            default -> throw unsupportedFormat();
        };
    }

    private boolean isAllowedFormat(byte[] data, Format format) {
        return switch (format) {
            case JPG -> data.length >= 3
                    && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF;
            case PNG -> data.length >= 8
                    && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G'
                    && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A;
            case WEBP -> data.length >= 12
                    && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                    && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
            case MP4 -> data.length >= 12
                    && data[4] == 'f' && data[5] == 't' && data[6] == 'y' && data[7] == 'p';
            case WEBM -> isWebm(data);
        };
    }

    private boolean isWebm(byte[] data) {
        if (data.length < 12 || (data[0] & 0xFF) != 0x1A || (data[1] & 0xFF) != 0x45
                || (data[2] & 0xFF) != 0xDF || (data[3] & 0xFF) != 0xA3) {
            return false;
        }
        int lastIndex = Math.min(data.length - 4, 4096);
        for (int i = 4; i <= lastIndex; i++) {
            if (data[i] == 'w' && data[i + 1] == 'e' && data[i + 2] == 'b' && data[i + 3] == 'm') {
                return true;
            }
        }
        return false;
    }

    private ResponseStatusException unsupportedFormat() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Only JPG, PNG, WEBP, MP4, or WEBM files are allowed");
    }

    private void ensureCloudinaryConfigured() {
        if (!cloudinary.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is not set up");
        }
    }

    private void validateCaptions(String captionEn, String captionMr) {
        if (captionEn.length() > 150 || captionMr.length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Captions must be 150 characters or fewer");
        }
    }
}