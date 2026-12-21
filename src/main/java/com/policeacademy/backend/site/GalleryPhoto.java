package com.policeacademy.backend.site;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "gallery_photos")
public class GalleryPhoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "image_url", nullable = false, length = 500)
    private String imageUrl;

    @Column(name = "public_id", nullable = false, length = 200)
    private String publicId;

    @Column(name = "caption", nullable = false, length = 150)
    private String captionEn;

    @Column(name = "caption_mr", nullable = false, length = 150)
    private String captionMr;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected GalleryPhoto() {
    }

    public GalleryPhoto(String imageUrl, String publicId, String captionEn, String captionMr) {
        this.imageUrl = imageUrl;
        this.publicId = publicId;
        this.captionEn = captionEn;
        this.captionMr = captionMr;
    }

    @PrePersist
    void setCreatedAtIfMissing() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getPublicId() {
        return publicId;
    }

    public String getCaptionEn() {
        return captionEn;
    }

    public void setCaptionEn(String captionEn) {
        this.captionEn = captionEn;
    }

    public String getCaptionMr() {
        return captionMr;
    }

    public void setCaptionMr(String captionMr) {
        this.captionMr = captionMr;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
