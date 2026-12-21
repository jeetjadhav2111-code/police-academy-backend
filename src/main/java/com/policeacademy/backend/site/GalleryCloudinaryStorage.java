package com.policeacademy.backend.site;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

@Component
public class GalleryCloudinaryStorage {

    public record UploadedImage(String imageUrl, String publicId) {
    }

    private final Cloudinary cloudinary;

    public GalleryCloudinaryStorage(@Value("${CLOUDINARY_URL:}") String cloudinaryUrl) {
        this.cloudinary = cloudinaryUrl.isBlank() ? null : new Cloudinary(cloudinaryUrl);
    }

    public boolean isConfigured() {
        return cloudinary != null;
    }

    public UploadedImage upload(byte[] image) throws IOException {
        return upload(image, "image");
    }

    public UploadedImage uploadVideo(byte[] video) throws IOException {
        return upload(video, "video");
    }

    private UploadedImage upload(byte[] content, String resourceType) throws IOException {
        Map<String, Object> options = ObjectUtils.asMap(
                "folder", "academy-gallery", "resource_type", resourceType);
        Map<?, ?> result = content.length > 100_000_000L
                ? cloudinary.uploader().uploadLarge(content, options)
                : cloudinary.uploader().upload(content, options);
        return new UploadedImage((String) result.get("secure_url"), (String) result.get("public_id"));
    }

    public void delete(String publicId) throws IOException {
        delete(publicId, "image");
    }

    public void delete(String publicId, String resourceType) throws IOException {
        cloudinary.uploader().destroy(publicId, ObjectUtils.asMap("resource_type", resourceType));
    }
}