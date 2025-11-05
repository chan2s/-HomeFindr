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

        List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

        List<Booking> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);

        List<Booking> findByStatusOrderByCreatedAtDesc(Booking.BookingStatus status);

        @Query("SELECT b FROM Booking b WHERE b.property.id = :propertyId " +
                        "AND b.status IN (com.Sytem.HomeFindr.entity.Booking.BookingStatus.PENDING, " +
                        "com.Sytem.HomeFindr.entity.Booking.BookingStatus.CONFIRMED) " +
                        "AND ((b.checkInDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkOutDate BETWEEN :checkIn AND :checkOut) OR " +
                        "(b.checkInDate <= :checkIn AND b.checkOutDate >= :checkOut))")
        List<Booking> findConflictingBookings(@Param("propertyId") Long propertyId,
                        @Param("checkIn") LocalDate checkIn,
                        @Param("checkOut") LocalDate checkOut);
}