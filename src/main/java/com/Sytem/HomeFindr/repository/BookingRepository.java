package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

        // ✅ FIXED: Find bookings by user ID
        List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

        // ✅ FIXED: Find bookings by property ID
        List<Booking> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);

        // ✅ FIXED: Find bookings by property owner ID
        @Query("SELECT b FROM Booking b WHERE b.property.owner.id = :ownerId ORDER BY b.createdAt DESC")
        List<Booking> findByPropertyOwnerIdOrderByCreatedAtDesc(@Param("ownerId") Long ownerId);

        // ✅ FIXED: Find conflicting bookings
        @Query("SELECT b FROM Booking b WHERE b.property.id = :propertyId " +
                        "AND ((b.checkInDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkOutDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkInDate <= :checkIn AND b.checkOutDate >= :checkOut)) " +
                        "AND b.status IN (com.Sytem.HomeFindr.entity.Booking.BookingStatus.PENDING, " +
                        "com.Sytem.HomeFindr.entity.Booking.BookingStatus.CONFIRMED)")
        List<Booking> findConflictingBookings(@Param("propertyId") Long propertyId,
                        @Param("checkIn") LocalDate checkIn,
                        @Param("checkOut") LocalDate checkOut);

        // ✅ FIXED: Find active bookings for a property
        List<Booking> findByPropertyIdAndStatusIn(Long propertyId, List<Booking.BookingStatus> statuses);

        // ✅ ADDED: Find all bookings ordered by creation date
        List<Booking> findAllByOrderByCreatedAtDesc();

        // ✅ ADDED: Find bookings by status
        List<Booking> findByStatusOrderByCreatedAtDesc(Booking.BookingStatus status);

        // ✅ ADDED: Find upcoming bookings for user
        List<Booking> findByUserIdAndCheckInDateAfterOrderByCheckInDateAsc(Long userId, LocalDate date);

        // ✅ ADDED: Find past bookings for user
        List<Booking> findByUserIdAndCheckOutDateBeforeOrderByCheckOutDateDesc(Long userId, LocalDate date);

        // ✅ ADDED: Find current bookings for user (ongoing stays)
        @Query("SELECT b FROM Booking b WHERE b.user.id = :userId " +
                        "AND b.checkInDate <= :today AND b.checkOutDate >= :today " +
                        "ORDER BY b.checkInDate ASC")
        List<Booking> findByUserIdAndCheckInDateLessThanEqualAndCheckOutDateGreaterThanEqualOrderByCheckInDateAsc(
                        @Param("userId") Long userId,
                        @Param("today") LocalDate checkInDate,
                        @Param("today") LocalDate checkOutDate);
}