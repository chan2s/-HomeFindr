package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "admin_earnings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminEarnings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id")
    private Long bookingId;

    @Column(name = "property_id")
    private Long propertyId;

    @Column(name = "owner_id")
    private Long ownerId;

    @Column(name = "guest_id")
    private Long guestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "property_type")
    private Property.PropertyType propertyType;

    @Column(name = "total_amount", precision = 15, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "commission_amount", precision = 15, scale = 2)
    private BigDecimal commissionAmount;

    @Column(name = "owner_payout", precision = 15, scale = 2)
    private BigDecimal ownerPayout;

    @Column(name = "payout_status")
    @Enumerated(EnumType.STRING)
    private PayoutStatus payoutStatus;

    @Column(name = "transaction_date")
    private LocalDateTime transactionDate;

    @Column(name = "payout_date")
    private LocalDateTime payoutDate;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (transactionDate == null) {
            transactionDate = LocalDateTime.now();
        }

        // ✅ FIXED: Set payout status based on property type
        if (payoutStatus == null) {
            if (isBoardingHouseType()) {
                payoutStatus = PayoutStatus.NOT_APPLICABLE; // No payouts for boarding houses
            } else {
                payoutStatus = PayoutStatus.PENDING; // Payouts for hotels
            }
        }

        // ✅ FIXED: Ensure owner payout is zero for boarding houses
        if (isBoardingHouseType() && (ownerPayout == null || ownerPayout.compareTo(BigDecimal.ZERO) != 0)) {
            ownerPayout = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // ✅ NEW: Check if this is a boarding house earning
    public boolean isBoardingHouseType() {
        return propertyType == Property.PropertyType.BOARDING_HOUSE;
    }

    // ✅ NEW: Check if this is a hotel type earning
    public boolean isHotelType() {
        return propertyType == Property.PropertyType.HOTEL;
    }

    // ✅ NEW: Check if payout is applicable
    public boolean isPayoutApplicable() {
        return isHotelType() && payoutStatus != PayoutStatus.NOT_APPLICABLE;
    }

    public enum PayoutStatus {
        PENDING, // For hotels waiting for payout
        PROCESSING, // For hotels being processed
        PAID, // For hotels that have been paid out
        FAILED, // For failed payouts
        CANCELLED, // For cancelled payouts
        NOT_APPLICABLE // For boarding houses (no payout needed)
    }
}