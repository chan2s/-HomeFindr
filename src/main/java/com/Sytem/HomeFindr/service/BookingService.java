package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.Promotion;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class BookingService {

    private static final Logger logger = LoggerFactory.getLogger(BookingService.class);

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private UserService userService;

    @Autowired
    private PromotionService promotionService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private WalletService walletService;

    // FIXED: Improved availability check for boarding houses
    public boolean isPropertyAvailable(Long propertyId, LocalDate checkInDate, LocalDate checkOutDate,
            int reservedBeds, int numberOfPersons) {
        try {
            Property property = propertyService.getPropertyById(propertyId);
            if (property == null || !property.isAvailable()) {
                logger.warn("❌ Property not found or not available: {}", propertyId);
                return false;
            }

            // FIXED: For boarding houses, only check bed availability
            if (property.isBoardingHouseType()) {
                int currentlyAvailableBeds = property.getAvailableBeds() != null ? property.getAvailableBeds() : 0;
                boolean hasEnoughBeds = currentlyAvailableBeds >= numberOfPersons;

                logger.info("🏠 Boarding house bed check - Property: {}, Available: {}, Requested: {}, Can book: {}",
                        propertyId, currentlyAvailableBeds, numberOfPersons, hasEnoughBeds);

                return hasEnoughBeds;
            }

            // For hotels, check for overlapping bookings
            List<Booking> overlappingBookings = bookingRepository.findOverlappingBookings(
                    propertyId, checkInDate, checkOutDate);

            if (overlappingBookings.isEmpty()) {
                logger.info("✅ Hotel property {} available for dates {} to {}", propertyId, checkInDate, checkOutDate);
                return true;
            }

            logger.warn("❌ Hotel property {} has overlapping bookings", propertyId);
            return false;

        } catch (Exception e) {
            logger.error("❌ Error checking property availability: {}", e.getMessage());
            return false;
        }
    }

    @Transactional
    public Booking createBooking(User user, Long propertyId, LocalDate checkIn,
            LocalDate checkOut, int guests, int reservedBeds, int reservedRooms, int numberOfPersons) {
        try {
            logger.info(
                    "🎯 Creating booking - Property: {}, Dates: {} to {}, Guests: {}, Beds: {}, Rooms: {}, Persons: {}",
                    propertyId, checkIn, checkOut, guests, reservedBeds, reservedRooms, numberOfPersons);

            Property property = propertyService.getPropertyById(propertyId);
            if (property == null) {
                throw new RuntimeException("Property not found");
            }
            if (!property.getAvailable()) {
                throw new RuntimeException("Property is not available for booking");
            }

            // FIXED: Skip date validation for boarding houses
            if (!property.isBoardingHouseType()) {
                // Only validate dates for hotels
                if (checkIn.isBefore(LocalDate.now())) {
                    throw new RuntimeException("Check-in date cannot be in the past");
                }
                if (checkOut.isBefore(checkIn) || checkOut.isEqual(checkIn)) {
                    throw new RuntimeException("Check-out date must be after check-in date");
                }
            }

            // FIXED: Check availability - boarding houses won't fail on overlapping dates
            boolean isAvailable = isPropertyAvailable(propertyId, checkIn, checkOut, reservedBeds, numberOfPersons);
            if (!isAvailable) {
                if (property.isBoardingHouseType()) {
                    throw new RuntimeException("Not enough beds available. Only " +
                            (property.getAvailableBeds() != null ? property.getAvailableBeds() : 0)
                            + " beds remaining.");
                } else {
                    throw new RuntimeException("Property not available for selected dates");
                }
            }

            // Check capacity
            if (property.isBoardingHouseType()) {
                if (property.getAvailableBeds() == null || property.getAvailableBeds() < numberOfPersons) {
                    throw new RuntimeException("Not enough available beds. Available: " +
                            (property.getAvailableBeds() != null ? property.getAvailableBeds() : 0) +
                            ", Requested: " + numberOfPersons);
                }
            } else {
                if (property.getAvailableRooms() == null || property.getAvailableRooms() < reservedRooms) {
                    throw new RuntimeException("Not enough available rooms. Available: " +
                            (property.getAvailableRooms() != null ? property.getAvailableRooms() : 0) +
                            ", Requested: " + reservedRooms);
                }
            }

            // Calculate base price
            BigDecimal basePrice = calculateTotalPrice(property, checkIn, checkOut, guests, reservedBeds,
                    numberOfPersons);

            // Create booking builder
            Booking.BookingBuilder bookingBuilder = Booking.builder()
                    .user(user)
                    .property(property)
                    .checkInDate(checkIn)
                    .checkOutDate(checkOut)
                    .numberOfGuests(guests)
                    .reservedBeds(reservedBeds)
                    .reservedRooms(reservedRooms)
                    .numberOfPersons(numberOfPersons)
                    .status(Booking.BookingStatus.PENDING)
                    .totalPrice(basePrice)
                    .paymentStatus(Booking.PaymentStatus.AWAITING_PAYMENT)
                    .paymentMethod(Booking.PaymentMethod.GCASH)
                    .amountPaid(BigDecimal.ZERO)
                    .commissionAmount(BigDecimal.ZERO)
                    .ownerEarnings(BigDecimal.ZERO)
                    .refundAmount(BigDecimal.ZERO)
                    .checkedIn(false)
                    .checkedOut(false)
                    .createdAt(LocalDateTime.now());

            // FIXED: Set boarding house pricing - ALL PAYMENTS TO ADMIN
            if (property.isBoardingHouseType()) {
                BigDecimal monthlyPrice = property.getPricePerMonth() != null ? property.getPricePerMonth()
                        : BigDecimal.ZERO;
                BigDecimal reservationFee = monthlyPrice.multiply(new BigDecimal("0.08"));

                bookingBuilder
                        .monthlyPrice(monthlyPrice)
                        .reservationFee(reservationFee)
                        .totalPrice(reservationFee); // Only reservation fee to admin

                logger.info("💰 Boarding house pricing - Monthly: ₱{}, Reservation Fee (8%): ₱{}",
                        monthlyPrice, reservationFee);
            }

            Booking booking = bookingBuilder.build();

            // Apply promotion if available (only for hotels)
            if (!property.isBoardingHouseType()) {
                List<Promotion> activePromos = promotionService.getCurrentlyActivePromotions(propertyId);
                if (!activePromos.isEmpty()) {
                    Promotion bestPromo = activePromos.stream()
                            .max(Comparator.comparing(Promotion::getDiscountPercentage))
                            .orElse(null);
                    if (bestPromo != null) {
                        BigDecimal discount = basePrice
                                .multiply(BigDecimal.valueOf(bestPromo.getDiscountPercentage() / 100.0));
                        BigDecimal finalPrice = basePrice.subtract(discount);
                        booking.setTotalPrice(finalPrice);
                        booking.setAppliedPromotion(bestPromo);
                        promotionService.incrementUsage(bestPromo.getId());
                        logger.info("🎉 Applied promotion: {}% discount", bestPromo.getDiscountPercentage());
                    }
                }
            }

            // FIXED: AUTOMATICALLY MARK PROPERTY AS FULLY BOOKED TO PREVENT DOUBLE
            // BOOKING
            property.markAsFullyBooked();
            logger.info("🔒 Property {} automatically marked as fully booked to prevent double booking", propertyId);

            propertyService.updateProperty(property);
            Booking savedBooking = bookingRepository.save(booking);

            // FIXED: DO NOT process payment here - payment happens when guest actually
            // pays!
            // Payment will be processed in PaymentService.verifyGcashPayment() or
            // processManualPayment()

            logger.info("✅ Created booking with ID: {} for property: {} - Status: AWAITING_PAYMENT",
                    savedBooking.getId(), propertyId);
            return savedBooking;

        } catch (Exception e) {
            logger.error("❌ Error creating booking: {}", e.getMessage());
            throw e;
        }
    }

    public boolean isPropertyAvailable(Long propertyId, LocalDate checkIn, LocalDate checkOut) {
        List<Booking> conflictingBookings = bookingRepository
                .findConflictingBookings(propertyId, checkIn, checkOut);
        return conflictingBookings.isEmpty();
    }

    public BigDecimal calculateTotalPrice(Property property, LocalDate checkIn, LocalDate checkOut,
            int guests, int reservedBeds, int numberOfPersons) {

        if (property.isBoardingHouseType()) {
            // Only reservation fee to admin
            BigDecimal monthlyPrice = property.getPricePerMonth() != null ? property.getPricePerMonth()
                    : BigDecimal.ZERO;
            BigDecimal reservationFee = monthlyPrice.multiply(new BigDecimal("0.08"));
            logger.info("🏠 Boarding house reservation fee calculation: ₱{} monthly × 8% = ₱{}",
                    monthlyPrice, reservationFee);
            return reservationFee;
        } else {
            // Full amount to admin for hotels
            long days = ChronoUnit.DAYS.between(checkIn, checkOut);
            if (days <= 0) {
                throw new RuntimeException("Invalid date range");
            }
            BigDecimal basePrice = property.getPricePerNight().multiply(BigDecimal.valueOf(days));
            logger.info("🏨 Hotel price calculation: ₱{} × {} days = ₱{}",
                    property.getPricePerNight(), days, basePrice);
            return basePrice;
        }
    }

    public List<Booking> getUserBookings(Long userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Optional<Booking> getBookingById(Long bookingId) {
        return bookingRepository.findById(bookingId);
    }

    public Booking updateBooking(Booking booking) {
        return bookingRepository.save(booking);
    }

    public List<Booking> getBookingsByPropertyId(Long propertyId) {
        return bookingRepository.findByPropertyIdOrderByCreatedAtDesc(propertyId);
    }

    public List<Booking> getBookingsByOwnerId(Long ownerId) {
        return bookingRepository.findByPropertyOwnerIdOrderByCreatedAtDesc(ownerId);
    }

    public boolean hasActiveBookings(Long propertyId) {
        List<Booking> activeBookings = bookingRepository.findByPropertyIdAndStatusIn(
                propertyId,
                List.of(Booking.BookingStatus.PENDING, Booking.BookingStatus.CONFIRMED,
                        Booking.BookingStatus.RESERVED));
        return !activeBookings.isEmpty();
    }

    public List<Booking> getAllBookings() {
        return bookingRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<Booking> getBookingsByStatus(Booking.BookingStatus status) {
        return bookingRepository.findByStatusOrderByCreatedAtDesc(status);
    }

    public List<Booking> getUpcomingUserBookings(Long userId) {
        return bookingRepository.findByUserIdAndCheckInDateAfterOrderByCheckInDateAsc(userId, LocalDate.now());
    }

    public List<Booking> getPastUserBookings(Long userId) {
        return bookingRepository.findByUserIdAndCheckOutDateBeforeOrderByCheckOutDateDesc(userId, LocalDate.now());
    }

    public List<Booking> getCurrentUserBookings(Long userId) {
        LocalDate today = LocalDate.now();
        return bookingRepository
                .findByUserIdAndCheckInDateLessThanEqualAndCheckOutDateGreaterThanEqualOrderByCheckInDateAsc(
                        userId, today, today);
    }

    @Transactional
    public Booking cancelBooking(Long bookingId, String reason) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        logger.info("🔄 Processing cancellation for booking {} - Status: {}, Checked In: {}, Payment Status: {}",
                bookingId, booking.getStatus(), booking.isCheckedIn(), booking.getPaymentStatus());

        // ENHANCED: Comprehensive cancellation validation
        if (booking.getStatus() == Booking.BookingStatus.CANCELLED) {
            throw new RuntimeException("Booking is already cancelled");
        }

        if (booking.getStatus() == Booking.BookingStatus.COMPLETED) {
            throw new RuntimeException("Cannot cancel completed booking");
        }

        if (booking.isCheckedIn()) {
            throw new RuntimeException("Cannot cancel booking. Guest has already checked in.");
        }

        // ENHANCED: Check if booking can be cancelled based on your policy
        if (!canCancelBooking(bookingId)) {
            Map<String, Object> validation = validateCancellation(bookingId);
            List<String> reasons = (List<String>) validation.get("reasons");
            String errorMessage = "This booking cannot be cancelled. ";
            if (!reasons.isEmpty()) {
                errorMessage += String.join(", ", reasons);
            } else {
                errorMessage += "The cancellation period may have expired or the booking is not in a cancellable state.";
            }
            throw new RuntimeException(errorMessage);
        }

        // Calculate refund amount with progressive penalty
        BigDecimal refundAmount = booking.calculateRefundAmount();
        booking.setRefundAmount(refundAmount);
        booking.markAsCancelled(reason);

        // NEW: Release property and mark it as available again
        Property property = booking.getProperty();
        if (property.isBoardingHouseType()) {
            property.releaseBeds(
                    booking.getNumberOfPersons() != null ? booking.getNumberOfPersons() : booking.getReservedBeds());
        } else {
            property.releaseRooms(booking.getReservedRooms());
        }
        property.markAsAvailable();
        propertyService.updateProperty(property);

        // FIXED: Process refund from admin wallet ONLY if payment was made
        if (refundAmount.compareTo(BigDecimal.ZERO) > 0 && booking.isPaid()) {
            try {
                User admin = userService.findAdminUser();
                if (admin != null) {
                    // Deduct refund from admin wallet
                    walletService.deductFromWallet(admin.getId(), refundAmount,
                            "Refund for cancelled booking #" + booking.getId());

                    // Add refund to guest wallet
                    walletService.addToWallet(booking.getUser().getId(), refundAmount,
                            "Refund for cancelled booking #" + booking.getId());

                    logger.info(
                            "💰 Refund of ₱{} processed - Deducted from admin wallet, added to guest wallet for booking {}",
                            refundAmount, booking.getId());
                } else {
                    logger.warn("⚠️ Admin user not found - refund not processed for booking {}", booking.getId());
                }
            } catch (Exception e) {
                logger.error("❌ Error processing refund for booking {}: {}", booking.getId(), e.getMessage());
                // Continue with cancellation even if wallet operations fail
            }
        }

        Booking cancelledBooking = bookingRepository.save(booking);

        logger.info("✅ SUCCESS: Cancelled booking {} with refund: ₱{}", bookingId, refundAmount);
        logger.info("📋 Cancellation details - Status: {}, Checked In: {}, Reason: {}",
                booking.getStatus(), booking.isCheckedIn(), reason);
        logger.info("📋 Cancellation policy applied: {}", booking.getDetailedCancellationInfo());

        return cancelledBooking;
    }

    // NEW: Check-in guest
    @Transactional
    public Booking checkInGuest(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        if (!booking.canCheckIn()) {
            throw new RuntimeException("Guest cannot check in at this time");
        }

        booking.markAsCheckedIn();
        Booking checkedInBooking = bookingRepository.save(booking);

        logger.info("✅ Guest checked in for booking: {}", bookingId);
        return checkedInBooking;
    }

    // ✅ NEW: Check-out guest
    @Transactional
    public Booking checkOutGuest(Long bookingId, String checkoutNotes) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        if (!booking.canCheckOut()) {
            throw new RuntimeException("Guest cannot check out at this time");
        }

        booking.markAsCheckedOut(checkoutNotes);

        // Release property resources upon checkout
        Property property = booking.getProperty();
        if (property.isBoardingHouseType()) {
            property.releaseBeds(
                    booking.getNumberOfPersons() != null ? booking.getNumberOfPersons() : booking.getReservedBeds());
        } else {
            property.releaseRooms(booking.getReservedRooms());
        }
        property.markAsAvailable();
        propertyService.updateProperty(property);

        // Mark booking as completed
        booking.setStatus(Booking.BookingStatus.COMPLETED);

        Booking checkedOutBooking = bookingRepository.save(booking);

        logger.info("✅ Guest checked out for booking: {} with notes: {}", bookingId, checkoutNotes);
        return checkedOutBooking;
    }

    // NEW: Get check-in status
    public boolean isGuestCheckedIn(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));
        return booking.isCheckedIn();
    }

    // ✅ NEW: Get check-out status
    public boolean isGuestCheckedOut(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));
        return booking.isCheckedOut();
    }

    // ✅ NEW: Get bookings that are checked in but not checked out (ready for
    // checkout)
    public List<Booking> getBookingsReadyForCheckout(Long ownerId) {
        List<Booking> allBookings = getBookingsByOwnerId(ownerId);
        return allBookings.stream()
                .filter(booking -> booking.isCheckedIn() && !booking.isCheckedOut() &&
                        (booking.getStatus() == Booking.BookingStatus.CONFIRMED ||
                                booking.getStatus() == Booking.BookingStatus.RESERVED))
                .collect(Collectors.toList());
    }

    @Transactional
    public Booking confirmBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        if (!booking.isPaid()) {
            throw new RuntimeException("Booking must be paid before confirmation");
        }

        Property property = booking.getProperty();
        if (property.isBoardingHouseType()) {
            booking.setStatus(Booking.BookingStatus.RESERVED);
        } else {
            booking.setStatus(Booking.BookingStatus.CONFIRMED);
        }

        Booking confirmedBooking = bookingRepository.save(booking);
        logger.info("✅ Confirmed booking: {}", bookingId);
        return confirmedBooking;
    }

    @Transactional
    public Booking completeBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        // Release property resources
        Property property = booking.getProperty();
        if (property.isBoardingHouseType()) {
            property.releaseBeds(
                    booking.getNumberOfPersons() != null ? booking.getNumberOfPersons() : booking.getReservedBeds());
        } else {
            property.releaseRooms(booking.getReservedRooms());
        }
        property.markAsAvailable();
        propertyService.updateProperty(property);

        booking.setStatus(Booking.BookingStatus.COMPLETED);
        Booking completedBooking = bookingRepository.save(booking);
        logger.info("✅ Completed booking: {}", bookingId);
        return completedBooking;
    }

    public String getCancellationInfo(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));
        return booking.getCancellationPolicyDescription();
    }

    public boolean canCancelBooking(Long bookingId) {
        try {
            Booking booking = bookingRepository.findById(bookingId)
                    .orElseThrow(() -> new RuntimeException("Booking not found"));

            boolean isCancellableStatus = (booking.getStatus() == Booking.BookingStatus.PENDING ||
                    booking.getStatus() == Booking.BookingStatus.CONFIRMED ||
                    booking.getStatus() == Booking.BookingStatus.RESERVED);

            boolean isNotCheckedIn = !booking.isCheckedIn();
            boolean canFullRefund = booking.canCancelWithFullRefund();
            boolean canPartialRefund = booking.canCancelWithPartialRefund();

            boolean canCancel = isCancellableStatus && isNotCheckedIn && (canFullRefund || canPartialRefund);

            logger.info("🔍 CANCELLATION DEBUG for booking {}:", bookingId);
            logger.info("   - Status: {}", booking.getStatus());
            logger.info("   - Checked in: {}", booking.isCheckedIn());
            logger.info("   - Is cancellable status: {}", isCancellableStatus);
            logger.info("   - Is not checked in: {}", isNotCheckedIn);
            logger.info("   - Can full refund: {}", canFullRefund);
            logger.info("   - Can partial refund: {}", canPartialRefund);
            logger.info("   - Final can cancel: {}", canCancel);

            if (booking.isHotelBooking()) {
                LocalDate today = LocalDate.now();
                long daysUntilCheckIn = ChronoUnit.DAYS.between(today, booking.getCheckInDate());
                logger.info("   - Hotel booking - Days until check-in: {}", daysUntilCheckIn);
                logger.info("   - Created at: {}", booking.getCreatedAt());
                logger.info("   - 24h deadline: {}", booking.getCreatedAt().plusHours(24));
                logger.info("   - Current time: {}", LocalDateTime.now());
                logger.info("   - Within 24h: {}", LocalDateTime.now().isBefore(booking.getCreatedAt().plusHours(24)));
            } else {
                logger.info("   - Boarding house booking");
                logger.info("   - Created at: {}", booking.getCreatedAt());
                logger.info("   - 24h deadline: {}", booking.getCreatedAt().plusHours(24));
                logger.info("   - Current time: {}", LocalDateTime.now());
                logger.info("   - Within 24h: {}", LocalDateTime.now().isBefore(booking.getCreatedAt().plusHours(24)));
            }

            return canCancel;

        } catch (Exception e) {
            logger.error("❌ Error checking cancellation eligibility for booking {}: {}", bookingId, e.getMessage());
            return false;
        }
    }

    public Map<String, Object> validateCancellation(Long bookingId) {
        Map<String, Object> validation = new HashMap<>();
        try {
            Booking booking = bookingRepository.findById(bookingId)
                    .orElseThrow(() -> new RuntimeException("Booking not found"));

            boolean canCancel = true;
            List<String> reasons = new java.util.ArrayList<>();

            if (!(booking.getStatus() == Booking.BookingStatus.PENDING ||
                    booking.getStatus() == Booking.BookingStatus.CONFIRMED ||
                    booking.getStatus() == Booking.BookingStatus.RESERVED)) {
                canCancel = false;
                reasons.add("Booking is not in a cancellable state (current status: " + booking.getStatus() + ")");
            }

            if (booking.isCheckedIn()) {
                canCancel = false;
                reasons.add("Guest has already checked in");
            }

            if (booking.getStatus() == Booking.BookingStatus.CANCELLED) {
                canCancel = false;
                reasons.add("Booking is already cancelled");
            }

            if (booking.getStatus() == Booking.BookingStatus.COMPLETED) {
                canCancel = false;
                reasons.add("Booking is already completed");
            }

            if (!booking.canCancelWithFullRefund() && !booking.canCancelWithPartialRefund()) {
                canCancel = false;
                reasons.add("Cancellation period has expired");

                if (booking.isHotelBooking()) {
                    LocalDate today = LocalDate.now();
                    long daysUntilCheckIn = ChronoUnit.DAYS.between(today, booking.getCheckInDate());
                    reasons.add("Hotel: " + daysUntilCheckIn + " days until check-in (no refund available)");
                } else {
                    reasons.add("Boarding house: 24-hour free cancellation period has expired");
                }
            }

            validation.put("canCancel", canCancel);
            validation.put("reasons", reasons);
            validation.put("bookingStatus", booking.getStatus());
            validation.put("checkedIn", booking.isCheckedIn());
            validation.put("refundAmount", booking.calculateRefundAmount());
            validation.put("cancellationPolicy", booking.getCancellationPolicyDescription());
            validation.put("canFullRefund", booking.canCancelWithFullRefund());
            validation.put("canPartialRefund", booking.canCancelWithPartialRefund());

            logger.info("🔍 Cancellation validation - Can cancel: {}, Reasons: {}", canCancel, reasons);

        } catch (Exception e) {
            validation.put("canCancel", false);
            validation.put("reasons", List.of("Error validating cancellation: " + e.getMessage()));
            logger.error("❌ Error validating cancellation: {}", e.getMessage());
        }

        return validation;
    }

    public Map<String, Object> getCancellationDetails(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        Map<String, Object> details = new HashMap<>();
        details.put("canCancel", canCancelBooking(bookingId));
        details.put("refundAmount", booking.calculateRefundAmount());
        details.put("cancellationPolicy", booking.getCancellationPolicyDescription());
        details.put("detailedInfo", booking.getDetailedCancellationInfo());
        details.put("checkedIn", booking.isCheckedIn());
        details.put("isHotel", booking.isHotelBooking());
        details.put("bookingStatus", booking.getStatus());
        details.put("paymentStatus", booking.getPaymentStatus());
        details.put("canFullRefund", booking.canCancelWithFullRefund());
        details.put("canPartialRefund", booking.canCancelWithPartialRefund());

        Map<String, Object> validation = validateCancellation(bookingId);
        details.put("validation", validation);

        if (booking.isHotelBooking()) {
            LocalDate today = LocalDate.now();
            long daysUntilCheckIn = ChronoUnit.DAYS.between(today, booking.getCheckInDate());
            BigDecimal penalty = booking.calculateHotelCancellationPenalty();

            details.put("daysUntilCheckIn", daysUntilCheckIn);
            details.put("penaltyAmount", penalty);
        }

        return details;
    }

    public BigDecimal getRefundAmount(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));
        return booking.calculateRefundAmount();
    }

    @Transactional
    public Booking verifyGcashPayment(Long bookingId, String referenceNumber) {
        return paymentService.verifyGcashPayment(bookingId, referenceNumber);
    }

    public PaymentService.GcashPaymentInstructions getGcashPaymentInstructions(Long bookingId) {
        return paymentService.getGcashPaymentInstructions(bookingId);
    }

    public Booking.PaymentStatus checkPaymentStatus(Long bookingId) {
        return paymentService.checkPaymentStatus(bookingId);
    }

    @Transactional
    public Booking processManualPayment(Long bookingId, BigDecimal amount, String paymentMethod) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        booking.setAmountPaid(amount);
        booking.setPaymentStatus(Booking.PaymentStatus.PAID);
        booking.setPaidAt(LocalDateTime.now());

        if ("GCASH".equalsIgnoreCase(paymentMethod)) {
            booking.setPaymentMethod(Booking.PaymentMethod.GCASH);
        } else if ("PAYMAYA".equalsIgnoreCase(paymentMethod)) {
            booking.setPaymentMethod(Booking.PaymentMethod.PAYMAYA);
        } else if ("BANK_TRANSFER".equalsIgnoreCase(paymentMethod)) {
            booking.setPaymentMethod(Booking.PaymentMethod.BANK_TRANSFER);
        }

        // Calculate commission and owner earnings
        booking.setCommissionAmount(booking.calculateCommission());
        booking.setOwnerEarnings(booking.calculateOwnerEarnings());

        // FIXED: DO NOT process payment to wallet here
        // Payment processing is handled by PaymentService.processManualPayment()

        // Auto-confirm if fully paid
        if (amount.compareTo(booking.getTotalPrice()) >= 0) {
            if (booking.getProperty().isBoardingHouseType()) {
                booking.setStatus(Booking.BookingStatus.RESERVED);
            } else {
                booking.setStatus(Booking.BookingStatus.CONFIRMED);
            }
        }

        Booking paidBooking = bookingRepository.save(booking);
        logger.info("✅ Manual payment processed for booking {}: ₱{} via {} - Wallet will be updated by PaymentService",
                bookingId, amount, paymentMethod);
        return paidBooking;
    }

    @Transactional
    public Booking extendPaymentExpiry(Long bookingId, int additionalHours) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        if (booking.getPaymentExpiry() == null) {
            booking.setPaymentExpiry(LocalDateTime.now().plusHours(additionalHours));
        } else {
            booking.setPaymentExpiry(booking.getPaymentExpiry().plusHours(additionalHours));
        }

        Booking updatedBooking = bookingRepository.save(booking);
        logger.info("✅ Extended payment expiry for booking {} by {} hours", bookingId, additionalHours);
        return updatedBooking;
    }

    public Map<String, Object> getBookingStatistics(Long userId) {
        Map<String, Object> stats = new HashMap<>();
        List<Booking> userBookings = getUserBookings(userId);

        long totalBookings = userBookings.size();
        long upcomingBookings = getUpcomingUserBookings(userId).size();
        long currentBookings = getCurrentUserBookings(userId).size();
        long completedBookings = getPastUserBookings(userId).size();
        long cancelledBookings = userBookings.stream()
                .filter(b -> b.getStatus() == Booking.BookingStatus.CANCELLED)
                .count();

        // ✅ NEW: Checkout statistics
        long checkedInBookings = userBookings.stream()
                .filter(Booking::isCheckedIn)
                .count();

        long checkedOutBookings = userBookings.stream()
                .filter(Booking::isCheckedOut)
                .count();

        long readyForCheckout = userBookings.stream()
                .filter(b -> b.isCheckedIn() && !b.isCheckedOut())
                .count();

        BigDecimal totalSpent = userBookings.stream()
                .filter(b -> b.getPaymentStatus() == Booking.PaymentStatus.PAID)
                .map(Booking::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        stats.put("totalBookings", totalBookings);
        stats.put("upcomingBookings", upcomingBookings);
        stats.put("currentBookings", currentBookings);
        stats.put("completedBookings", completedBookings);
        stats.put("cancelledBookings", cancelledBookings);
        stats.put("checkedInBookings", checkedInBookings);
        stats.put("checkedOutBookings", checkedOutBookings);
        stats.put("readyForCheckout", readyForCheckout);
        stats.put("totalSpent", totalSpent);

        return stats;
    }

    @Transactional
    public void cleanupExpiredBookings() {
        try {
            LocalDateTime now = LocalDateTime.now();
            List<Booking> expiredBookings = bookingRepository.findByPaymentStatusAndPaymentExpiryBefore(
                    Booking.PaymentStatus.AWAITING_PAYMENT, now);

            for (Booking booking : expiredBookings) {
                booking.markAsPaymentExpired();
                booking.setStatus(Booking.BookingStatus.CANCELLED);
                booking.setCancellationReason("Payment not completed within time limit");

                // Release property resources
                Property property = booking.getProperty();
                if (property.isBoardingHouseType()) {
                    property.releaseBeds(booking.getNumberOfPersons() != null ? booking.getNumberOfPersons()
                            : booking.getReservedBeds());
                } else {
                    property.releaseRooms(booking.getReservedRooms());
                }
                property.markAsAvailable();
                propertyService.updateProperty(property);

                logger.info("🔄 Cleaned up expired booking: {}", booking.getId());
            }

            bookingRepository.saveAll(expiredBookings);
            logger.info("✅ Cleaned up {} expired bookings", expiredBookings.size());
        } catch (Exception e) {
            logger.error("❌ Error cleaning up expired bookings: {}", e.getMessage());
        }
    }

    public List<Booking> getBookingsByPaymentStatus(Booking.PaymentStatus paymentStatus) {
        return bookingRepository.findByPaymentStatusOrderByCreatedAtDesc(paymentStatus);
    }

    public List<Booking> getBookingsAwaitingPayment() {
        return bookingRepository.findByPaymentStatus(Booking.PaymentStatus.AWAITING_PAYMENT);
    }
}