package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

        List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

        List<Booking> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);

        @Query("SELECT b FROM Booking b WHERE b.property.owner.id = :ownerId ORDER BY b.createdAt DESC")
        List<Booking> findByPropertyOwnerIdOrderByCreatedAtDesc(@Param("ownerId") Long ownerId);

        // ✅ FIXED: Added the missing findOverlappingBookings method
        @Query("SELECT b FROM Booking b WHERE b.property.id = :propertyId " +
                        "AND ((b.checkInDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkOutDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkInDate <= :checkIn AND b.checkOutDate >= :checkOut)) " +
                        "AND b.status IN (com.Sytem.HomeFindr.entity.Booking.BookingStatus.PENDING, " +
                        "com.Sytem.HomeFindr.entity.Booking.BookingStatus.CONFIRMED, " +
                        "com.Sytem.HomeFindr.entity.Booking.BookingStatus.RESERVED)")
        List<Booking> findOverlappingBookings(@Param("propertyId") Long propertyId,
                        @Param("checkIn") LocalDate checkIn,
                        @Param("checkOut") LocalDate checkOut);

        @Query("SELECT b FROM Booking b WHERE b.property.id = :propertyId " +
                        "AND ((b.checkInDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkOutDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkInDate <= :checkIn AND b.checkOutDate >= :checkOut)) " +
                        "AND b.status IN (com.Sytem.HomeFindr.entity.Booking.BookingStatus.PENDING, " +
                        "com.Sytem.HomeFindr.entity.Booking.BookingStatus.CONFIRMED, " +
                        "com.Sytem.HomeFindr.entity.Booking.BookingStatus.RESERVED)")
        List<Booking> findConflictingBookings(@Param("propertyId") Long propertyId,
                        @Param("checkIn") LocalDate checkIn,
                        @Param("checkOut") LocalDate checkOut);

        List<Booking> findByPropertyIdAndStatusIn(Long propertyId, List<Booking.BookingStatus> statuses);

        List<Booking> findAllByOrderByCreatedAtDesc();

        List<Booking> findByStatusOrderByCreatedAtDesc(Booking.BookingStatus status);

        List<Booking> findByUserIdAndCheckInDateAfterOrderByCheckInDateAsc(Long userId, LocalDate date);

        List<Booking> findByUserIdAndCheckOutDateBeforeOrderByCheckOutDateDesc(Long userId, LocalDate date);

        // ✅ FIXED: Corrected method signature with proper parameters
        @Query("SELECT b FROM Booking b WHERE b.user.id = :userId " +
                        "AND b.checkInDate <= :checkInDate AND b.checkOutDate >= :checkOutDate " +
                        "ORDER BY b.checkInDate ASC")
        List<Booking> findByUserIdAndCheckInDateLessThanEqualAndCheckOutDateGreaterThanEqualOrderByCheckInDateAsc(
                        @Param("userId") Long userId,
                        @Param("checkInDate") LocalDate checkInDate,
                        @Param("checkOutDate") LocalDate checkOutDate);

        List<Booking> findByPaymentStatusOrderByCreatedAtDesc(Booking.PaymentStatus paymentStatus);

        List<Booking> findByPaymentStatusAndPaymentExpiryBefore(Booking.PaymentStatus paymentStatus,
                        LocalDateTime expiryTime);

        List<Booking> findByPaymentStatus(Booking.PaymentStatus paymentStatus);
}