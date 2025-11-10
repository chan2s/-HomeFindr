package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.Promotion;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.BookingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class BookingService {

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private UserService userService;

    @Autowired
    private PromotionService promotionService;

    @Transactional
    public Booking createBooking(User user, Long propertyId, LocalDate checkIn,
            LocalDate checkOut, int guests) {
        Property property = propertyService.getPropertyById(propertyId);

        if (property == null) {
            throw new RuntimeException("Property not found");
        }

        if (!property.getAvailable()) {
            throw new RuntimeException("Property is not available for booking");
        }

        if (!isPropertyAvailable(propertyId, checkIn, checkOut)) {
            throw new RuntimeException("Property not available for selected dates");
        }

        if (checkIn.isBefore(LocalDate.now())) {
            throw new RuntimeException("Check-in date cannot be in the past");
        }

        if (checkOut.isBefore(checkIn) || checkOut.isEqual(checkIn)) {
            throw new RuntimeException("Check-out date must be after check-in date");
        }

        BigDecimal basePrice = calculateTotalPrice(property, checkIn, checkOut);

        Booking booking = Booking.builder()
                .user(user)
                .property(property)
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .numberOfGuests(guests)
                .status(Booking.BookingStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();

        // Apply promotion if available
        List<Promotion> activePromos = promotionService.getCurrentlyActivePromotions(propertyId);
        if (!activePromos.isEmpty()) {
            // Select the best promotion (highest discount)
            Promotion bestPromo = activePromos.stream()
                    .max(Comparator.comparing(Promotion::getDiscountPercentage))
                    .orElse(null);
            if (bestPromo != null) {
                BigDecimal discount = basePrice.multiply(BigDecimal.valueOf(bestPromo.getDiscountPercentage() / 100));
                BigDecimal finalPrice = basePrice.subtract(discount);
                booking.setTotalPrice(finalPrice);
                booking.setAppliedPromotion(bestPromo);
                promotionService.incrementUsage(bestPromo.getId());
            }
        } else {
            booking.setTotalPrice(basePrice);
        }

        // Mark property as unavailable when booking is created
        propertyService.markPropertyAsUnavailable(propertyId);

        return bookingRepository.save(booking);
    }

    @Transactional
    public Booking confirmBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        // Property should already be unavailable, but ensure it stays that way
        Property property = booking.getProperty();
        if (property.getAvailable()) {
            propertyService.markPropertyAsUnavailable(property.getId());
        }

        booking.setStatus(Booking.BookingStatus.CONFIRMED);
        return bookingRepository.save(booking);
    }

    @Transactional
    public Booking cancelBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        // Mark property as available again when booking is cancelled
        propertyService.markPropertyAsAvailable(booking.getProperty().getId());

        booking.setStatus(Booking.BookingStatus.CANCELLED);
        return bookingRepository.save(booking);
    }

    @Transactional
    public Booking completeBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        // Mark property as available again when booking is completed
        propertyService.markPropertyAsAvailable(booking.getProperty().getId());

        booking.setStatus(Booking.BookingStatus.COMPLETED);
        return bookingRepository.save(booking);
    }

    // ✅ ADDED: Get user bookings
    public List<Booking> getUserBookings(Long userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    // ✅ ADDED: Get booking by ID
    public Optional<Booking> getBookingById(Long bookingId) {
        return bookingRepository.findById(bookingId);
    }

    // ✅ ADDED: Update booking
    public Booking updateBooking(Booking booking) {
        return bookingRepository.save(booking);
    }

    // ✅ ADDED: Check if property is available for dates
    public boolean isPropertyAvailable(Long propertyId, LocalDate checkIn, LocalDate checkOut) {
        List<Booking> conflictingBookings = bookingRepository
                .findConflictingBookings(propertyId, checkIn, checkOut);
        return conflictingBookings.isEmpty();
    }

    // ✅ ADDED: Calculate total price
    public BigDecimal calculateTotalPrice(Property property, LocalDate checkIn, LocalDate checkOut) {
        long days = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (days <= 0) {
            throw new RuntimeException("Invalid date range");
        }
        return property.getPricePerNight().multiply(BigDecimal.valueOf(days));
    }

    // ✅ ADDED: Get bookings by property ID
    public List<Booking> getBookingsByPropertyId(Long propertyId) {
        return bookingRepository.findByPropertyIdOrderByCreatedAtDesc(propertyId);
    }

    // ✅ ADDED: Get bookings by owner ID
    public List<Booking> getBookingsByOwnerId(Long ownerId) {
        return bookingRepository.findByPropertyOwnerIdOrderByCreatedAtDesc(ownerId);
    }

    // ✅ ADDED: Check if property has active bookings
    public boolean hasActiveBookings(Long propertyId) {
        List<Booking> activeBookings = bookingRepository.findByPropertyIdAndStatusIn(
                propertyId,
                List.of(Booking.BookingStatus.PENDING, Booking.BookingStatus.CONFIRMED));
        return !activeBookings.isEmpty();
    }

    // ✅ ADDED: Get all bookings (for admin purposes)
    public List<Booking> getAllBookings() {
        return bookingRepository.findAllByOrderByCreatedAtDesc();
    }

    // ✅ ADDED: Get bookings by status
    public List<Booking> getBookingsByStatus(Booking.BookingStatus status) {
        return bookingRepository.findByStatusOrderByCreatedAtDesc(status);
    }

    // ✅ ADDED: Get upcoming bookings for user
    public List<Booking> getUpcomingUserBookings(Long userId) {
        return bookingRepository.findByUserIdAndCheckInDateAfterOrderByCheckInDateAsc(userId, LocalDate.now());
    }

    // ✅ ADDED: Get past bookings for user
    public List<Booking> getPastUserBookings(Long userId) {
        return bookingRepository.findByUserIdAndCheckOutDateBeforeOrderByCheckOutDateDesc(userId, LocalDate.now());
    }

    // ✅ ADDED: Get current bookings for user (ongoing stays)
    public List<Booking> getCurrentUserBookings(Long userId) {
        LocalDate today = LocalDate.now();
        return bookingRepository
                .findByUserIdAndCheckInDateLessThanEqualAndCheckOutDateGreaterThanEqualOrderByCheckInDateAsc(
                        userId, today, today);
    }
}