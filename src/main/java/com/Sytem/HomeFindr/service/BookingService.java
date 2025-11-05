package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.BookingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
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

    public Booking createBooking(User user, Long propertyId, LocalDate checkIn,
            LocalDate checkOut, int guests) {
        Property property = propertyService.getPropertyById(propertyId);

        if (property == null || !property.getAvailable()) {
            throw new RuntimeException("Property not available");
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

        Booking booking = Booking.builder()
                .user(user)
                .property(property)
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .numberOfGuests(guests)
                .totalPrice(calculateTotalPrice(property, checkIn, checkOut))
                .status(Booking.BookingStatus.PENDING) // Use enum
                .createdAt(LocalDateTime.now())
                .build();

        return bookingRepository.save(booking);
    }

    public List<Booking> getUserBookings(Long userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Optional<Booking> getBookingById(Long bookingId) {
        return bookingRepository.findById(bookingId);
    }

    public Booking confirmBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        booking.setStatus(Booking.BookingStatus.CONFIRMED); // Use enum
        return bookingRepository.save(booking);
    }

    public Booking cancelBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        // Allow cancellation only if check-in is at least 2 days away
        if (booking.getCheckInDate().isBefore(LocalDate.now().plusDays(2))) {
            throw new RuntimeException("Cannot cancel booking within 2 days of check-in");
        }

        booking.setStatus(Booking.BookingStatus.CANCELLED); // Use enum
        return bookingRepository.save(booking);
    }

    public boolean isPropertyAvailable(Long propertyId, LocalDate checkIn, LocalDate checkOut) {
        List<Booking> conflictingBookings = bookingRepository
                .findConflictingBookings(propertyId, checkIn, checkOut);
        return conflictingBookings.isEmpty();
    }

    public BigDecimal calculateTotalPrice(Property property, LocalDate checkIn, LocalDate checkOut) {
        long days = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (days <= 0) {
            throw new RuntimeException("Invalid date range");
        }
        return property.getPricePerNight().multiply(BigDecimal.valueOf(days));
    }

    public List<Booking> getBookingsByPropertyId(Long propertyId) {
        return bookingRepository.findByPropertyIdOrderByCreatedAtDesc(propertyId);
    }
}