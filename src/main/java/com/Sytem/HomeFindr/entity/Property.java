package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;
import lombok.*;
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

    // ✅ FIXED: Monthly price for boarding houses with proper initialization
    @Column(name = "price_per_month", precision = 10, scale = 2)
    private BigDecimal pricePerMonth = BigDecimal.ZERO;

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

    // ✅ ENHANCED: Boarding House Specific Fields
    @Column(name = "room_count")
    private Integer roomCount;

    @Column(name = "beds_per_room")
    private Integer bedsPerRoom;

    @Enumerated(EnumType.STRING)
    @Column(name = "rent_type")
    private RentType rentType;

    @Column(name = "total_capacity")
    private Integer totalCapacity;

    // ✅ NEW: Availability tracking
    @Column(name = "available_beds")
    private Integer availableBeds;

    @Column(name = "available_rooms")
    private Integer availableRooms;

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

    // ✅ Commission rate with dynamic default
    @Column(name = "commission_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal commissionRate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Transient
    private List<String> amenities = new ArrayList<>();

    @Transient
    private List<PropertyImage> images = new ArrayList<>();

    // Property Type Enum - ONLY HOTEL and BOARDING_HOUSE
    public enum PropertyType {
        HOTEL("Hotel"),
        BOARDING_HOUSE("Boarding House");

        private final String displayName;

        PropertyType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    // ✅ FIXED: Rent Type Enum - ADDED PER_MONTH option
    public enum RentType {
        PER_PERSON("Per Person"),
        PER_ROOM("Per Room"),
        WHOLE_PROPERTY("Whole Property"),
        PER_MONTH("Per Month");

        private final String displayName;

        RentType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    // Constructors
    public Property() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        this.isAvailable = true;
        this.status = "ACTIVE";
        this.reviewCount = 0;
        initializeAvailability();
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
        this.commissionRate = calculateDefaultCommissionRate();
        initializeAvailability();
    }

    // ✅ ENHANCED: Boarding House specific constructor
    public Property(String title, String description, String location,
            String city, BigDecimal pricePerMonth, PropertyType propertyType,
            Integer roomCount, Integer bedsPerRoom, RentType rentType, User owner) {
        this(title, description, location, city, pricePerMonth, propertyType, owner);
        this.pricePerMonth = pricePerMonth != null ? pricePerMonth : BigDecimal.ZERO;
        this.roomCount = roomCount;
        this.bedsPerRoom = bedsPerRoom;
        this.rentType = rentType;
        this.totalCapacity = calculateTotalCapacity();
        initializeAvailability();
    }

    // ✅ NEW: Initialize availability based on property type
    private void initializeAvailability() {
        if (isBoardingHouseType()) {
            this.availableBeds = this.totalCapacity != null ? this.totalCapacity : 0;
            this.availableRooms = this.roomCount != null ? this.roomCount : 0;
        } else {
            this.availableBeds = this.maxGuests != null ? this.maxGuests : 0;
            this.availableRooms = this.bedrooms != null ? this.bedrooms : 0;
        }
    }

    // ✅ ENHANCED: Calculate total capacity based on room count and beds per room
    public Integer calculateTotalCapacity() {
        if (roomCount != null && bedsPerRoom != null) {
            return roomCount * bedsPerRoom;
        }
        return maxGuests != null ? maxGuests : 0;
    }

    // ✅ ENHANCED: Calculate default commission rate - FIXED to 8% for all
    public BigDecimal calculateDefaultCommissionRate() {
        // Fixed 8% commission for all property types
        return new BigDecimal("8.00");
    }

    // ✅ FIXED: Get appropriate price based on property type with null safety
    public BigDecimal getAppropriatePrice() {
        if (isBoardingHouseType()) {
            return getPricePerMonth() != null ? getPricePerMonth() : BigDecimal.ZERO;
        }
        return getPricePerNight() != null ? getPricePerNight() : BigDecimal.ZERO;
    }

    // ✅ NEW: Calculate reservation fee (8% of monthly price)
    public BigDecimal calculateReservationFee() {
        if (isBoardingHouseType()) {
            BigDecimal monthlyPrice = getPricePerMonth();
            if (monthlyPrice != null && monthlyPrice.compareTo(BigDecimal.ZERO) > 0) {
                return monthlyPrice.multiply(new BigDecimal("0.08"));
            }
        }
        return BigDecimal.ZERO;
    }

    // ✅ NEW: Check if property has available beds
    public boolean hasAvailableBeds(int requestedBeds) {
        if (!isBoardingHouseType())
            return true;
        return availableBeds != null && availableBeds >= requestedBeds;
    }

    // ✅ NEW: Check if property has available rooms
    public boolean hasAvailableRooms(int requestedRooms) {
        if (isBoardingHouseType())
            return true;
        return availableRooms != null && availableRooms >= requestedRooms;
    }

    // ✅ NEW: Reserve beds (for boarding houses) - automatically decrement
    public boolean reserveBeds(int bedsToReserve) {
        if (!hasAvailableBeds(bedsToReserve)) {
            return false;
        }
        this.availableBeds -= bedsToReserve;
        updateOverallAvailability();
        return true;
    }

    // ✅ NEW: Release beds (for boarding houses)
    public void releaseBeds(int bedsToRelease) {
        this.availableBeds = Math.min((this.availableBeds != null ? this.availableBeds : 0) + bedsToRelease,
                this.totalCapacity != null ? this.totalCapacity : 0);
        updateOverallAvailability();
    }

    // ✅ NEW: Reserve rooms (for hotels)
    public boolean reserveRooms(int roomsToReserve) {
        if (!hasAvailableRooms(roomsToReserve)) {
            return false;
        }
        this.availableRooms -= roomsToReserve;
        updateOverallAvailability();
        return true;
    }

    // ✅ NEW: Release rooms (for hotels)
    public void releaseRooms(int roomsToRelease) {
        this.availableRooms = Math.min((this.availableRooms != null ? this.availableRooms : 0) + roomsToRelease,
                this.bedrooms != null ? this.bedrooms : 0);
        updateOverallAvailability();
    }

    // ✅ NEW: Update overall availability based on current capacity
    private void updateOverallAvailability() {
        if (isBoardingHouseType()) {
            this.isAvailable = this.availableBeds != null && this.availableBeds > 0;
        } else {
            this.isAvailable = this.availableRooms != null && this.availableRooms > 0;
        }
        this.updatedAt = LocalDateTime.now();
    }

    // ✅ NEW: Mark property as fully booked regardless of remaining capacity
    public void markAsFullyBooked() {
        this.isAvailable = false;
        if (this.availableBeds != null) {
            this.availableBeds = 0;
        }
        if (this.availableRooms != null) {
            this.availableRooms = 0;
        }
        this.updatedAt = LocalDateTime.now();
        System.out.println("🔒 Property " + id + " marked as fully booked - Available: " + isAvailable + ", Beds: "
                + availableBeds + ", Rooms: " + availableRooms);
    }

    // ✅ NEW: Check if property has any active bookings
    public boolean hasActiveBookings() {
        return !isAvailable;
    }

    // ✅ ENHANCED: Check if property is a hotel type
    public boolean isHotelType() {
        return this.propertyType == PropertyType.HOTEL;
    }

    // ✅ ENHANCED: Check if property is a boarding house type
    public boolean isBoardingHouseType() {
        return this.propertyType == PropertyType.BOARDING_HOUSE;
    }

    // ✅ ENHANCED: Get commission rate description - FIXED to 8%
    public String getCommissionRateDescription() {
        return "8% reservation fee";
    }

    // ✅ ENHANCED: Get rent type description
    public String getRentTypeDescription() {
        if (rentType != null) {
            return rentType.getDisplayName();
        }
        return "Not specified";
    }

    @Column(name = "hotel_name")
    private String hotelName;

    // ADD THESE GETTERS AND SETTERS (put them with other getters/setters)
    public String getHotelName() {
        return hotelName;
    }

    public void setHotelName(String hotelName) {
        this.hotelName = hotelName;
    }

    // ✅ ENHANCED: Get formatted capacity info
    public String getCapacityInfo() {
        if (isBoardingHouseType()) {
            if (roomCount != null && bedsPerRoom != null) {
                return roomCount + " rooms × " + bedsPerRoom + " beds each = " + totalCapacity + " total capacity ("
                        + availableBeds + " available)";
            }
        }
        if (maxGuests != null && maxGuests > 0) {
            return "Up to " + maxGuests + " guests (" + availableRooms + " rooms available)";
        }
        return "Capacity not specified";
    }

    // ✅ ENHANCED: Mark property as booked (unavailable)
    public void markAsBooked() {
        this.isAvailable = false;
        this.updatedAt = LocalDateTime.now();
    }

    // ✅ ENHANCED: Mark property as available
    public void markAsAvailable() {
        this.isAvailable = true;
        this.updatedAt = LocalDateTime.now();
    }

    // ✅ ENHANCED: Check if property is available for booking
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
        return pricePerNight != null ? pricePerNight : BigDecimal.ZERO;
    }

    public void setPricePerNight(BigDecimal pricePerNight) {
        this.pricePerNight = pricePerNight;
    }

    // ✅ FIXED: Monthly price getter and setter with null safety
    public BigDecimal getPricePerMonth() {
        return pricePerMonth != null ? pricePerMonth : BigDecimal.ZERO;
    }

    public void setPricePerMonth(BigDecimal pricePerMonth) {
        this.pricePerMonth = pricePerMonth != null ? pricePerMonth : BigDecimal.ZERO;
    }

    public PropertyType getPropertyType() {
        return propertyType;
    }

    // ✅ ENHANCED: Set property type and auto-set commission rate
    public void setPropertyType(PropertyType propertyType) {
        this.propertyType = propertyType;
        // Auto-set commission rate when property type is set
        if (this.commissionRate == null) {
            this.commissionRate = calculateDefaultCommissionRate();
        }
        initializeAvailability();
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
        if (!isBoardingHouseType()) {
            this.availableRooms = bedrooms;
            updateOverallAvailability();
        }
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
        // Update total capacity if not a boarding house
        if (!isBoardingHouseType() && maxGuests != null) {
            this.totalCapacity = maxGuests;
            this.availableBeds = maxGuests;
        }
    }

    // ✅ ENHANCED: Room count getter and setter
    public Integer getRoomCount() {
        return roomCount;
    }

    public void setRoomCount(Integer roomCount) {
        this.roomCount = roomCount;
        this.totalCapacity = calculateTotalCapacity();
        if (isBoardingHouseType()) {
            this.availableRooms = roomCount;
            this.availableBeds = this.totalCapacity;
        }
        updateOverallAvailability();
    }

    // ✅ ENHANCED: Beds per room getter and setter
    public Integer getBedsPerRoom() {
        return bedsPerRoom;
    }

    public void setBedsPerRoom(Integer bedsPerRoom) {
        this.bedsPerRoom = bedsPerRoom;
        this.totalCapacity = calculateTotalCapacity();
        if (isBoardingHouseType()) {
            this.availableBeds = this.totalCapacity;
        }
        updateOverallAvailability();
    }

    // ✅ ENHANCED: Rent type getter and setter
    public RentType getRentType() {
        return rentType;
    }

    public void setRentType(RentType rentType) {
        this.rentType = rentType;
    }

    // ✅ ENHANCED: Total capacity getter and setter
    public Integer getTotalCapacity() {
        return totalCapacity != null ? totalCapacity : calculateTotalCapacity();
    }

    public void setTotalCapacity(Integer totalCapacity) {
        this.totalCapacity = totalCapacity;
    }

    // ✅ NEW: Available beds getter and setter
    public Integer getAvailableBeds() {
        if (availableBeds == null) {
            // Initialize if null
            if (isBoardingHouseType()) {
                availableBeds = getTotalCapacity();
            } else {
                availableBeds = maxGuests != null ? maxGuests : 0;
            }
        }
        return availableBeds;
    }

    public void setAvailableBeds(Integer availableBeds) {
        this.availableBeds = availableBeds;
        updateOverallAvailability();
    }

    // ✅ NEW: Available rooms getter and setter
    public Integer getAvailableRooms() {
        if (availableRooms == null) {
            // Initialize if null
            if (isBoardingHouseType()) {
                availableRooms = roomCount != null ? roomCount : 0;
            } else {
                availableRooms = bedrooms != null ? bedrooms : 0;
            }
        }
        return availableRooms;
    }

    public void setAvailableRooms(Integer availableRooms) {
        this.availableRooms = availableRooms;
        updateOverallAvailability();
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

            // Use the correct path that matches your controller mapping
            formattedUrls.add("/owner/properties/image/" + filename);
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

        // Use the correct path that matches your controller mapping
        return "/owner/properties/image/" + filename;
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
                ", pricePerMonth=" + pricePerMonth +
                ", type=" + propertyType +
                ", roomCount=" + roomCount +
                ", bedsPerRoom=" + bedsPerRoom +
                ", rentType=" + rentType +
                ", totalCapacity=" + totalCapacity +
                ", availableBeds=" + availableBeds +
                ", availableRooms=" + availableRooms +
                ", available=" + isAvailable +
                ", commissionRate=" + commissionRate +
                ", totalImages=" + getTotalImages() +
                '}';
    }

    public String getFormattedPrice() {
        if (isBoardingHouseType()) {
            return "₱" + String.format("%,.2f", getPricePerMonth()) + "/month";
        } else {
            return "₱" + String.format("%,.2f", getPricePerNight()) + "/night";
        }
    }

    /**
     * Check if property has promotion (you can extend this based on your promotion
     * logic)
     */
    public boolean hasPromotion() {
        // Add your promotion logic here
        // Example: return this.promotion != null && this.promotion.isActive();
        return false; // Placeholder
    }

    /**
     * Get promotion description
     */
    public String getPromotionDescription() {
        // Add your promotion logic here
        // Example: return hasPromotion() ? this.promotion.getDescription() : "No
        // promotion";
        return "No promotion"; // Placeholder
    }
}