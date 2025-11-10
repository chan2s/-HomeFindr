package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "properties")
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false)
    private String location;

    private String address;
    private String city;
    private String province;

    @Column(name = "price_per_night", precision = 10, scale = 2)
    private BigDecimal pricePerNight;

    @Enumerated(EnumType.STRING)
    @Column(name = "property_type")
    private PropertyType propertyType;

    @Column(name = "main_image_url")
    private String mainImageUrl;

    @Column(name = "image_urls", length = 2000)
    private String imageUrls;

    private Integer bedrooms;
    private Integer bathrooms;

    @Column(name = "max_guests")
    private Integer maxGuests;

    private Double latitude;
    private Double longitude;

    @Column(name = "is_available")
    private Boolean isAvailable = true;

    private Double rating;

    @Column(name = "review_count")
    private Integer reviewCount = 0;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();

    private String status = "ACTIVE";

    // ✅ NEW: Commission rate with dynamic default
    @Column(name = "commission_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal commissionRate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Transient
    private List<String> amenities = new ArrayList<>();

    @Transient
    private List<PropertyImage> images = new ArrayList<>();

    // Property Type Enum
    public enum PropertyType {
        HOTEL,
        BOARDING_HOUSE
    }

    // Constructors
    public Property() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        this.isAvailable = true;
        this.status = "ACTIVE";
        this.reviewCount = 0;
        // Commission rate will be set based on property type when propertyType is set
    }

    public Property(String title, String description, String location,
            String city, BigDecimal pricePerNight, PropertyType propertyType, User owner) {
        this();
        this.title = title;
        this.description = description;
        this.location = location;
        this.city = city;
        this.pricePerNight = pricePerNight;
        this.propertyType = propertyType;
        this.owner = owner;
        // Set commission rate based on property type
        this.commissionRate = calculateDefaultCommissionRate();
    }

    // ✅ NEW: Calculate default commission rate based on property type
    public BigDecimal calculateDefaultCommissionRate() {
        if (this.propertyType != null) {
            // Hotel types get 12.5% commission (middle of 10-15%)
            if (isHotelType()) {
                return new BigDecimal("12.50");
            }
            // Boarding House types get 7% commission
            else if (isBoardingHouseType()) {
                return new BigDecimal("7.00");
            }
        }
        // Default commission for other property types
        return new BigDecimal("10.00");
    }

    // ✅ NEW: Check if property is a hotel type
    public boolean isHotelType() {
        return this.propertyType == PropertyType.HOTEL;
    }

    // ✅ NEW: Check if property is a boarding house type
    public boolean isBoardingHouseType() {
        return this.propertyType == PropertyType.BOARDING_HOUSE;
    }

    // ✅ NEW: Get commission rate description
    public String getCommissionRateDescription() {
        if (isHotelType()) {
            return "12.5% commission (10-15% range for hotels)";
        } else if (isBoardingHouseType()) {
            return "7% monthly commission for boarding houses";
        } else {
            return "10% standard commission";
        }
    }

    // ✅ NEW: Mark property as booked (unavailable)
    public void markAsBooked() {
        this.isAvailable = false;
        this.updatedAt = LocalDateTime.now();
    }

    // ✅ NEW: Mark property as available
    public void markAsAvailable() {
        this.isAvailable = true;
        this.updatedAt = LocalDateTime.now();
    }

    // ✅ NEW: Check if property is available for booking
    public boolean isAvailableForBooking() {
        return Boolean.TRUE.equals(isAvailable);
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }

    public BigDecimal getPricePerNight() {
        return pricePerNight;
    }

    public void setPricePerNight(BigDecimal pricePerNight) {
        this.pricePerNight = pricePerNight;
    }

    public PropertyType getPropertyType() {
        return propertyType;
    }

    // ✅ UPDATED: Set property type and auto-set commission rate
    public void setPropertyType(PropertyType propertyType) {
        this.propertyType = propertyType;
        // Auto-set commission rate when property type is set
        if (this.commissionRate == null) {
            this.commissionRate = calculateDefaultCommissionRate();
        }
    }

    public String getMainImageUrl() {
        return mainImageUrl;
    }

    public void setMainImageUrl(String mainImageUrl) {
        this.mainImageUrl = mainImageUrl;
    }

    public String getImageUrls() {
        return imageUrls;
    }

    public void setImageUrls(String imageUrls) {
        this.imageUrls = imageUrls;
    }

    public Integer getBedrooms() {
        return bedrooms;
    }

    public void setBedrooms(Integer bedrooms) {
        this.bedrooms = bedrooms;
    }

    public Integer getBathrooms() {
        return bathrooms;
    }

    public void setBathrooms(Integer bathrooms) {
        this.bathrooms = bathrooms;
    }

    public Integer getMaxGuests() {
        return maxGuests;
    }

    public void setMaxGuests(Integer maxGuests) {
        this.maxGuests = maxGuests;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Boolean getAvailable() {
        return isAvailable;
    }

    public void setAvailable(Boolean available) {
        this.isAvailable = available;
        this.updatedAt = LocalDateTime.now();
    }

    public Boolean isAvailable() {
        return isAvailable;
    }

    public Double getRating() {
        return rating;
    }

    public void setRating(Double rating) {
        this.rating = rating;
    }

    public Integer getReviewCount() {
        return reviewCount;
    }

    public void setReviewCount(Integer reviewCount) {
        this.reviewCount = reviewCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    // ✅ NEW: Commission rate getter and setter
    public BigDecimal getCommissionRate() {
        return commissionRate;
    }

    public void setCommissionRate(BigDecimal commissionRate) {
        this.commissionRate = commissionRate;
    }

    public User getOwner() {
        return owner;
    }

    public void setOwner(User owner) {
        this.owner = owner;
    }

    public List<String> getAmenities() {
        return amenities;
    }

    public void setAmenities(List<String> amenities) {
        this.amenities = amenities;
    }

    public List<PropertyImage> getImages() {
        return images;
    }

    public void setImages(List<PropertyImage> images) {
        this.images = images;
    }

    // ✅ ENHANCED: Better helper methods for multiple images
    public List<String> getImageUrlsAsList() {
        List<String> urls = new ArrayList<>();
        if (imageUrls != null && !imageUrls.trim().isEmpty()) {
            String[] urlArray = imageUrls.split(",");
            for (String url : urlArray) {
                String trimmedUrl = url.trim();
                if (!trimmedUrl.isEmpty()) {
                    urls.add(trimmedUrl);
                }
            }
        }
        return urls;
    }

    // ✅ ENHANCED: Set image URLs from list with automatic main image handling
    public void setImageUrlsFromList(List<String> urls) {
        if (urls != null && !urls.isEmpty()) {
            this.imageUrls = String.join(",", urls);
            // Automatically set first image as main image if not already set
            if (this.mainImageUrl == null || this.mainImageUrl.isEmpty()) {
                this.mainImageUrl = urls.get(0);
            }
        } else {
            this.imageUrls = null;
            this.mainImageUrl = null;
        }
    }

    // ✅ NEW: Add single image URL to existing images
    public void addImageUrl(String imageUrl) {
        List<String> currentUrls = getImageUrlsAsList();
        if (!currentUrls.contains(imageUrl)) {
            currentUrls.add(imageUrl);
            setImageUrlsFromList(currentUrls);
        }
    }

    // ✅ NEW: Remove image URL from existing images
    public void removeImageUrl(String imageUrl) {
        List<String> currentUrls = getImageUrlsAsList();
        currentUrls.remove(imageUrl);
        setImageUrlsFromList(currentUrls);

        // If removed image was the main image, set a new main image
        if (imageUrl.equals(mainImageUrl) && !currentUrls.isEmpty()) {
            this.mainImageUrl = currentUrls.get(0);
        }
    }

    // ✅ FIXED: Get all image URLs with proper formatting for guest pages
    public List<String> getFormattedImageUrls() {
        List<String> formattedUrls = new ArrayList<>();
        List<String> rawUrls = getImageUrlsAsList();

        for (String url : rawUrls) {
            if (url == null || url.trim().isEmpty()) {
                continue;
            }

            // Extract just the filename
            String filename = url.trim();
            if (filename.contains("/")) {
                filename = filename.substring(filename.lastIndexOf("/") + 1);
            }
            if (filename.contains("\\")) {
                filename = filename.substring(filename.lastIndexOf("\\") + 1);
            }

            // Add with /properties/ prefix for guest pages static serving
            formattedUrls.add("/properties/" + filename);
        }
        return formattedUrls;
    }

    // ✅ FIXED: Get formatted main image URL for guest pages
    public String getFormattedMainImageUrl() {
        if (mainImageUrl == null || mainImageUrl.isEmpty()) {
            return null;
        }

        // Extract just the filename
        String filename = mainImageUrl;
        if (filename.contains("/")) {
            filename = filename.substring(filename.lastIndexOf("/") + 1);
        }
        if (filename.contains("\\")) {
            filename = filename.substring(filename.lastIndexOf("\\") + 1);
        }

        // Return path for guest pages - use /properties/ for static serving
        return "/properties/" + filename;
    }

    // ✅ NEW: Check if property has multiple images
    public boolean hasMultipleImages() {
        return getImageUrlsAsList().size() > 1;
    }

    // ✅ NEW: Get total number of images
    public int getTotalImages() {
        return getImageUrlsAsList().size();
    }

    // ✅ NEW: Update timestamp before persisting
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    @Override
    public String toString() {
        return "Property{" +
                "id=" + id +
                ", title='" + title + '\'' +
                ", city='" + city + '\'' +
                ", pricePerNight=" + pricePerNight +
                ", type=" + propertyType +
                ", available=" + isAvailable +
                ", commissionRate=" + commissionRate +
                ", totalImages=" + getTotalImages() +
                '}';
    }
}