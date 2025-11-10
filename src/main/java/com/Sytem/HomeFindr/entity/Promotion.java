package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "promotions")
public class Promotion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PromoType promoType;

    // ✅ NEW: Property type to distinguish between Hotel and BH promotions
    @Enumerated(EnumType.STRING)
    @Column(name = "property_type", nullable = false)
    private PropertyType propertyType;

    @Column(nullable = false)
    private Double discountPercentage;

    // ✅ NEW: For BH promotions - duration in months
    private Integer durationMonths;

    // ✅ NEW: For BH promotions - minimum stay requirement
    private Integer minStayMonths;

    // ✅ NEW: For BH promotions - group size
    private Integer groupSize;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    private Integer usageLimit;
    private Integer currentUsage = 0;

    @Column(nullable = false)
    private Boolean isActive = true;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (currentUsage == null) {
            currentUsage = 0;
        }
        if (isActive == null) {
            isActive = true;
        }
    }

    // Check if promo is currently active
    public boolean isCurrentlyActive() {
        LocalDate today = LocalDate.now();
        return isActive &&
                !today.isBefore(startDate) &&
                !today.isAfter(endDate) &&
                (usageLimit == null || currentUsage < usageLimit);
    }

    public enum PromoType {
        // Hotel Promotions
        INTRODUCTORY("🎁 Introductory", "For new properties to attract first guests", "20% off for first-time bookers"),
        SEASONAL("🌞 Seasonal", "Perfect for holidays and special seasons", "Summer special: 15% off June-August"),
        PACKAGE("📦 Package", "Combine with amenities for added value", "Romantic package: Room + dinner + flowers"),

        // Boarding House Promotions
        INTRODUCTORY_BH("🎁 Introductory Discount", "For newly listed BHs to attract first tenants",
                "20% off for your first month!"),
        LONG_STAY("📅 Long-Stay Discount", "Reward longer tenants with discounted rates",
                "Stay 6 months, get 1 month free"),
        GROUP_BOOKING("👯 Group Booking Promo", "For multiple people booking together",
                "Book 3 slots, get 4th at half price");

        private final String displayName;
        private final String description;
        private final String example;

        PromoType(String displayName, String description, String example) {
            this.displayName = displayName;
            this.description = description;
            this.example = example;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

        public String getExample() {
            return example;
        }
    }

    // ✅ NEW: Property type enum
    public enum PropertyType {
        HOTEL("🏨 Hotel"),
        BOARDING_HOUSE("🏠 Boarding House");

        private final String displayName;

        PropertyType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    // ✅ FIXED: Get promo types based on property type - use enum values directly
    public static List<PromoType> getPromoTypesForProperty(PropertyType propertyType) {
        if (propertyType == PropertyType.HOTEL) {
            return List.of(PromoType.INTRODUCTORY, PromoType.SEASONAL, PromoType.PACKAGE);
        } else if (propertyType == PropertyType.BOARDING_HOUSE) {
            return List.of(PromoType.INTRODUCTORY_BH, PromoType.LONG_STAY, PromoType.GROUP_BOOKING);
        }
        return List.of(); // fallback
    }

    // ✅ NEW: Helper method to determine if promotion is for BH
    public boolean isForBoardingHouse() {
        return this.propertyType == PropertyType.BOARDING_HOUSE;
    }

    // ✅ NEW: Helper method to determine if promotion is for Hotel
    public boolean isForHotel() {
        return this.propertyType == PropertyType.HOTEL;
    }
}