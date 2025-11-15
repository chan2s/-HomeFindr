package com.Sytem.HomeFindr.entity;

import java.util.UUID;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "bookings")
public class Booking {

    private static final Logger logger = LoggerFactory.getLogger(Booking.class);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "check_in_date")
    private LocalDate checkInDate;

    @Column(name = "check_out_date")
    private LocalDate checkOutDate;

    @Column(name = "number_of_guests")
    private Integer numberOfGuests;

    @Column(name = "reserved_beds")
    private Integer reservedBeds;

    @Column(name = "reserved_rooms")
    private Integer reservedRooms;

    @Column(name = "number_of_persons")
    private Integer numberOfPersons;

    @Enumerated(EnumType.STRING)
    private BookingStatus status;

    @Column(name = "total_price")
    private BigDecimal totalPrice;

    @Column(name = "monthly_price", precision = 15, scale = 2)
    private BigDecimal monthlyPrice;

    @Column(name = "reservation_fee", precision = 15, scale = 2)
    private BigDecimal reservationFee;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status")
    private PaymentStatus paymentStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method")
    private PaymentMethod paymentMethod;

    @Column(name = "payment_reference")
    private String paymentReference;

    @Column(name = "payment_expiry")
    private LocalDateTime paymentExpiry;

    @Column(name = "amount_paid", precision = 15, scale = 2)
    private BigDecimal amountPaid;

    @Column(name = "commission_amount", precision = 15, scale = 2)
    private BigDecimal commissionAmount;

    @Column(name = "owner_earnings", precision = 15, scale = 2)
    private BigDecimal ownerEarnings;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancellation_reason")
    private String cancellationReason;

    @Column(name = "refund_amount", precision = 15, scale = 2)
    private BigDecimal refundAmount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "property_id")
    private Property property;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "promotion_id")
    private Promotion appliedPromotion;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (status == null) {
            status = BookingStatus.PENDING;
        }
        if (paymentStatus == null) {
            paymentStatus = PaymentStatus.AWAITING_PAYMENT;
        }
        if (paymentMethod == null) {
            paymentMethod = PaymentMethod.GCASH;
        }
        if (amountPaid == null) {
            amountPaid = BigDecimal.ZERO;
        }
        if (commissionAmount == null) {
            commissionAmount = BigDecimal.ZERO;
        }
        if (ownerEarnings == null) {
            ownerEarnings = BigDecimal.ZERO;
        }
        if (refundAmount == null) {
            refundAmount = BigDecimal.ZERO;
        }
        if (reservationFee == null) {
            reservationFee = BigDecimal.ZERO;
        }
        if (monthlyPrice == null) {
            monthlyPrice = BigDecimal.ZERO;
        }
        if (paymentExpiry == null) {
            paymentExpiry = LocalDateTime.now().plusHours(1);
        }
        if (paymentReference == null) {
            paymentReference = "HF" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }

        if (property != null) {
            if (property.isBoardingHouseType()) {
                this.reservedBeds = this.numberOfPersons != null ? this.numberOfPersons : 1;
                this.reservedRooms = 0;
                if (this.monthlyPrice == null || this.monthlyPrice.compareTo(BigDecimal.ZERO) == 0) {
                    this.monthlyPrice = property.getPricePerMonth();
                }
            } else {
                this.reservedRooms = 1;
                this.reservedBeds = this.numberOfGuests != null ? this.numberOfGuests : 1;
            }
        }
    }

    public enum BookingStatus {
        PENDING,
        CONFIRMED,
        CANCELLED,
        COMPLETED,
        RESERVED
    }

    public enum PaymentStatus {
        PENDING,
        PAID,
        PARTIALLY_PAID,
        REFUNDED,
        CANCELLED,
        AWAITING_PAYMENT,
        PAYMENT_FAILED,
        EXPIRED
    }

    public enum PaymentMethod {
        GCASH("GCash"),
        PAYMAYA("Maya"),
        GRAB_PAY("GrabPay"),
        BANK_TRANSFER("Bank Transfer"),
        CREDIT_CARD("Credit Card");

        private final String displayName;

        PaymentMethod(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    // ✅ FIXED: All payments go to ADMIN only
    public void markAsPaid() {
        this.paymentStatus = PaymentStatus.PAID;
        this.paidAt = LocalDateTime.now();

        if (isBoardingHouseReservation()) {
            // Boarding house: Only reservation fee (8%) to admin
            this.amountPaid = this.reservationFee;
            logger.info("🏠 Boarding house payment - Reservation fee paid to admin: ₱{}", this.reservationFee);
        } else {
            // Hotel: Full amount to admin
            this.amountPaid = this.totalPrice;
            logger.info("🏨 Hotel payment - Full amount paid to admin: ₱{}", this.totalPrice);
        }

        // Commission is what admin keeps
        this.commissionAmount = calculateCommission();
        // Owner earnings is what admin owes to owner (paid later) - ZERO for boarding
        // houses
        this.ownerEarnings = calculateOwnerEarnings();

        logger.info("💰 Payment to admin: ₱{}, Commission: ₱{}, Owner payout due: ₱{}",
                amountPaid, commissionAmount, ownerEarnings);
    }

    // ✅ FIXED: Commission calculation - ALL COMMISSION GOES TO ADMIN
    public BigDecimal calculateCommission() {
        if (isHotelBooking()) {
            // 12.5% commission for hotels
            return totalPrice.multiply(new BigDecimal("0.125"));
        } else {
            // 8% reservation fee for boarding houses
            return reservationFee;
        }
    }

    // ✅ FIXED: Owner earnings - ONLY FOR HOTELS, ZERO FOR BOARDING HOUSES
    public BigDecimal calculateOwnerEarnings() {
        if (isHotelBooking()) {
            // For hotels: admin owes owner 87.5% (total - commission)
            return totalPrice.subtract(calculateCommission());
        } else {
            // For boarding houses: owner gets monthly rent directly from guest
            // Admin only keeps reservation fee, owes nothing to owner
            return BigDecimal.ZERO;
        }
    }

    // ✅ FIXED: Reservation fee calculation
    public BigDecimal calculateReservationFee() {
        if (isBoardingHouseReservation() && monthlyPrice != null) {
            return monthlyPrice.multiply(new BigDecimal("0.08"));
        }
        return BigDecimal.ZERO;
    }

    public boolean canCancelWithFullRefund() {
        if (status != BookingStatus.CONFIRMED && status != BookingStatus.PENDING && status != BookingStatus.RESERVED) {
            return false;
        }
        LocalDateTime cancellationDeadline = createdAt.plusHours(24);
        boolean within24Hours = LocalDateTime.now().isBefore(cancellationDeadline);
        boolean moreThan3DaysBeforeCheckin = checkInDate.isAfter(LocalDate.now().plusDays(3));
        return within24Hours && moreThan3DaysBeforeCheckin;
    }

    public boolean canCancelWithPartialRefund() {
        if (status != BookingStatus.CONFIRMED && status != BookingStatus.PENDING && status != BookingStatus.RESERVED) {
            return false;
        }
        LocalDateTime cancellationDeadline = createdAt.plusHours(24);
        boolean after24Hours = LocalDateTime.now().isAfter(cancellationDeadline);
        boolean lessThan3DaysBeforeCheckin = !checkInDate.isAfter(LocalDate.now().plusDays(3));
        boolean notSameDay = !checkInDate.isEqual(LocalDate.now());
        return after24Hours && lessThan3DaysBeforeCheckin && notSameDay;
    }

    public boolean isNoRefundScenario() {
        return checkInDate.isEqual(LocalDate.now()) ||
                status == BookingStatus.CANCELLED ||
                paymentStatus == PaymentStatus.REFUNDED;
    }

    public BigDecimal calculateRefundAmount() {
        if (canCancelWithFullRefund()) {
            return amountPaid;
        } else if (canCancelWithPartialRefund()) {
            if (isHotelBooking()) {
                return amountPaid.multiply(new BigDecimal("0.5"));
            } else {
                return BigDecimal.ZERO;
            }
        } else {
            return BigDecimal.ZERO;
        }
    }

    public long getNumberOfNights() {
        if (checkInDate == null || checkOutDate == null) {
            return 0;
        }
        return ChronoUnit.DAYS.between(checkInDate, checkOutDate);
    }

    public boolean isBoardingHouseReservation() {
        return property != null && property.isBoardingHouseType();
    }

    public boolean isHotelBooking() {
        return property != null && property.isHotelType();
    }

    public boolean isActive() {
        return status == BookingStatus.CONFIRMED || status == BookingStatus.RESERVED;
    }

    public boolean isPaid() {
        return paymentStatus == PaymentStatus.PAID;
    }

    public boolean isAwaitingPayment() {
        return paymentStatus == PaymentStatus.AWAITING_PAYMENT;
    }

    public boolean isPaymentExpired() {
        return paymentExpiry != null && LocalDateTime.now().isAfter(paymentExpiry);
    }

    public void markAsAwaitingPayment() {
        this.paymentStatus = PaymentStatus.AWAITING_PAYMENT;
        this.paymentExpiry = LocalDateTime.now().plusHours(1);
    }

    public void markAsPaymentFailed() {
        this.paymentStatus = PaymentStatus.PAYMENT_FAILED;
    }

    public void markAsPaymentExpired() {
        this.paymentStatus = PaymentStatus.EXPIRED;
    }

    public void markAsCancelled(String reason) {
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = LocalDateTime.now();
        this.cancellationReason = reason;
        this.refundAmount = calculateRefundAmount();
    }

    public String getCancellationPolicyDescription() {
        if (isHotelBooking()) {
            return "Hotel Cancellation Policy:\n" +
                    "• Cancel within 24 hours of booking: Full refund\n" +
                    "• Cancel less than 3 days before check-in: 50% refund\n" +
                    "• Same day cancellation/No show: No refund";
        } else {
            return "Boarding House Cancellation Policy:\n" +
                    "• Cancel within 24 hours of reservation: Full refund of reservation fee\n" +
                    "• Cancel after 24 hours: No refund of reservation fee\n" +
                    "• Monthly rent is paid directly to owner upon check-in";
        }
    }

    // ✅ FIXED: Updated payment confirmation message
    public String getPaymentConfirmationMessage() {
        if (isBoardingHouseReservation()) {
            return String.format(
                    "Boarding House Reservation Confirmed!%n" +
                            "Reservation Fee (8%%): ₱%,.2f paid to HomeFindr%n" +
                            "Monthly Rent: ₱%,.2f to be paid directly to owner upon check-in%n" +
                            "Your reservation is now confirmed!",
                    reservationFee, monthlyPrice);
        } else {
            return String.format(
                    "Hotel Booking Confirmed!%n" +
                            "Total Amount: ₱%,.2f paid to HomeFindr%n" +
                            "Owner will receive ₱%,.2f payout from HomeFindr%n" +
                            "Your booking is now confirmed!",
                    totalPrice, ownerEarnings);
        }
    }

    public long getPaymentExpiryMinutes() {
        if (paymentExpiry == null)
            return 0;
        return ChronoUnit.MINUTES.between(LocalDateTime.now(), paymentExpiry);
    }

    public boolean canProcessPayment() {
        return paymentStatus == PaymentStatus.AWAITING_PAYMENT &&
                !isPaymentExpired() &&
                status != BookingStatus.CANCELLED;
    }

    public BigDecimal getDisplayTotalPrice() {
        if (isBoardingHouseReservation()) {
            return reservationFee != null ? reservationFee : BigDecimal.ZERO;
        }
        return totalPrice != null ? totalPrice : BigDecimal.ZERO;
    }

    public void initializeBoardingHouseBooking(Property property, int numberOfPersons) {
        if (property.isBoardingHouseType()) {
            this.numberOfPersons = numberOfPersons;
            this.reservedBeds = numberOfPersons;
            this.monthlyPrice = property.getPricePerMonth();
            this.reservationFee = calculateReservationFee();
            this.totalPrice = this.reservationFee;
        }
    }

    public String getFormattedPriceDisplay() {
        if (isBoardingHouseReservation()) {
            return String.format("₱%,.2f / month (₱%,.2f reservation fee)",
                    monthlyPrice != null ? monthlyPrice : BigDecimal.ZERO,
                    reservationFee != null ? reservationFee : BigDecimal.ZERO);
        } else {
            return String.format("₱%,.2f / night",
                    totalPrice != null ? totalPrice : BigDecimal.ZERO);
        }
    }

    public boolean validateForPayment() {
        if (status == BookingStatus.CANCELLED) {
            return false;
        }
        if (isPaymentExpired()) {
            return false;
        }
        if (isBoardingHouseReservation()) {
            return reservationFee != null && reservationFee.compareTo(BigDecimal.ZERO) > 0;
        } else {
            return totalPrice != null && totalPrice.compareTo(BigDecimal.ZERO) > 0;
        }
    }

    public BigDecimal getTotalTransactionValue() {
        if (isBoardingHouseReservation()) {
            BigDecimal reservation = reservationFee != null ? reservationFee : BigDecimal.ZERO;
            BigDecimal monthly = monthlyPrice != null ? monthlyPrice : BigDecimal.ZERO;
            return reservation.add(monthly);
        } else {
            return totalPrice != null ? totalPrice : BigDecimal.ZERO;
        }
    }

    @Override
    public String toString() {
        return "Booking{" +
                "id=" + id +
                ", propertyId=" + (property != null ? property.getId() : "null") +
                ", userId=" + (user != null ? user.getId() : "null") +
                ", checkIn=" + checkInDate +
                ", checkOut=" + checkOutDate +
                ", status=" + status +
                ", paymentStatus=" + paymentStatus +
                ", totalPrice=" + totalPrice +
                ", monthlyPrice=" + monthlyPrice +
                ", reservationFee=" + reservationFee +
                ", commission=" + commissionAmount +
                ", ownerEarnings=" + ownerEarnings +
                ", isBoardingHouse=" + isBoardingHouseReservation() +
                '}';
    }
}