package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {

    // Find review by booking ID (ensures one review per booking)
    Optional<Review> findByBookingId(Long bookingId);

    // Find all reviews by a user
    List<Review> findByUserIdOrderByCreatedAtDesc(Long userId);
}