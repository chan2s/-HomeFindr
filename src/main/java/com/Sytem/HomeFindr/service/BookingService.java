package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.BookingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class BookingService {

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PropertyService propertyService;

    public Booking createBooking(User user, Long propertyId, LocalDate checkIn,
            LocalDate checkOut, int guests) {
        Property property = propertyService.getPropertyById(propertyId);

        if (property == null || !property.getAvailable()) {
            throw new RuntimeException("Property not available");
        }

        if (!isPropertyAvailable(propertyId, checkIn, checkOut)) {
            throw new RuntimeException("Property not available for selected dates");
        }

        Booking booking = new Booking();
        booking.setUser(user);
        booking.setProperty(property);
        booking.setCheckInDate(checkIn);
        booking.setCheckOutDate(checkOut);
        booking.setNumberOfGuests(guests);
        booking.setTotalPrice(calculateTotalPrice(property, checkIn, checkOut));

        return bookingRepository.save(booking);
    }

    public List<Booking> getUserBookings(Long userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public boolean isPropertyAvailable(Long propertyId, LocalDate checkIn, LocalDate checkOut) {
        List<Booking> conflictingBookings = bookingRepository
                .findConflictingBookings(propertyId, checkIn, checkOut);
        return conflictingBookings.isEmpty();
    }

    // Fix this method with proper imports
    public BigDecimal calculateTotalPrice(Property property, LocalDate checkIn, LocalDate checkOut) {
        long days = ChronoUnit.DAYS.between(checkIn, checkOut);
        return property.getPricePerNight().multiply(BigDecimal.valueOf(days));
    }
}