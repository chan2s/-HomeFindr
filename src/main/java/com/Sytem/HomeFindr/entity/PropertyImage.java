package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "property_images")
public class PropertyImage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String imageUrl;

    @Column(nullable = false)
    private String fileName;

    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    // Constructors
    public PropertyImage() {
    }

    public PropertyImage(String imageUrl, String fileName, Property property) {
        this.imageUrl = imageUrl;
        this.fileName = fileName;
        this.property = property;
    }

    public PropertyImage(String imageUrl, String fileName, String description, Property property) {
        this.imageUrl = imageUrl;
        this.fileName = fileName;
        this.description = description;
        this.property = property;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Property getProperty() {
        return property;
    }

    public void setProperty(Property property) {
        this.property = property;
    }

    // ✅ NEW: Get formatted image URL for web display
    public String getFormattedImageUrl() {
        if (imageUrl == null || imageUrl.isEmpty()) {
            return null;
        }
        if (imageUrl.startsWith("http") || imageUrl.startsWith("/")) {
            return imageUrl;
        }
        return "/properties/" + imageUrl;
    }

    // ✅ NEW: Check if image URL is valid
    public boolean hasValidImage() {
        return imageUrl != null && !imageUrl.trim().isEmpty();
    }

    @Override
    public String toString() {
        return "PropertyImage{" +
                "id=" + id +
                ", imageUrl='" + imageUrl + '\'' +
                ", fileName='" + fileName + '\'' +
                ", description='" + description + '\'' +
                ", propertyId=" + (property != null ? property.getId() : "null") +
                '}';
    }
}