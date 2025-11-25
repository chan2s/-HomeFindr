package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Review;
import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.ReviewRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ReviewService {

    private static final Logger logger = LoggerFactory.getLogger(ReviewService.class);

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private UserService userService;

    // Submit a new review
    @Transactional
    public Review submitReview(Long bookingId, Integer rating, String comment, User user) {
        try {
            logger.info("📝 Submitting review for booking {} by user {}", bookingId, user.getId());

            // Verify booking exists and belongs to user
            Optional<Booking> bookingOpt = bookingService.getBookingById(bookingId);
            if (bookingOpt.isEmpty()) {
                throw new RuntimeException("Booking not found");
            }

            Booking booking = bookingOpt.get();

            // Verify booking belongs to the user
            if (!booking.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("You can only review your own bookings");
            }

            // Check if booking is completed and checked out
            if (!booking.canUserReview()) {
                throw new RuntimeException("You can only review completed bookings after checkout");
            }

            // Check if review already exists for this booking
            Optional<Review> existingReview = reviewRepository.findByBookingId(bookingId);
            if (existingReview.isPresent()) {
                throw new RuntimeException("You have already reviewed this booking");
            }

            // Create and save the review
            Review review = new Review(booking, booking.getProperty(), user, rating, comment);
            Review savedReview = reviewRepository.save(review);

            logger.info("✅ Review submitted successfully for booking {}", bookingId);
            return savedReview;

        } catch (Exception e) {
            logger.error("❌ Error submitting review: {}", e.getMessage());
            throw e;
        }
    }

    // Check if user can review a booking
    public boolean canUserReviewBooking(Long bookingId, Long userId) {
        try {
            Optional<Booking> bookingOpt = bookingService.getBookingById(bookingId);
            if (bookingOpt.isEmpty()) {
                return false;
            }

            Booking booking = bookingOpt.get();

            // Check if booking belongs to user and is completed
            if (!booking.getUser().getId().equals(userId) ||
                    !booking.canUserReview()) {
                return false;
            }

            // Check if review already exists
            return reviewRepository.findByBookingId(bookingId).isEmpty();

        } catch (Exception e) {
            logger.error("Error checking review eligibility: {}", e.getMessage());
            return false;
        }
    }

    // Get review by booking ID
    public Optional<Review> getReviewByBookingId(Long bookingId) {
        return reviewRepository.findByBookingId(bookingId);
    }

    // Other methods for update, delete, etc.
    @Transactional
    public Review updateReview(Long reviewId, Integer rating, String comment, User user) {
        try {
            logger.info("📝 Updating review {} by user {}", reviewId, user.getId());

            Optional<Review> reviewOpt = reviewRepository.findById(reviewId);
            if (reviewOpt.isEmpty()) {
                throw new RuntimeException("Review not found");
            }

            Review review = reviewOpt.get();

            // Verify user owns the review
            if (!review.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("You can only update your own reviews");
            }

            // Update fields
            if (rating != null) {
                review.setRating(rating);
            }
            if (comment != null) {
                review.setComment(comment);
            }
            review.setUpdatedAt(LocalDateTime.now());

            Review updatedReview = reviewRepository.save(review);
            logger.info("✅ Review updated successfully: {}", reviewId);
            return updatedReview;

        } catch (Exception e) {
            logger.error("❌ Error updating review: {}", e.getMessage());
            throw e;
        }
    }

    @Transactional
    public void deleteReview(Long reviewId, User user) {
        try {
            logger.info("🗑️ Deleting review {} by user {}", reviewId, user.getId());

            Optional<Review> reviewOpt = reviewRepository.findById(reviewId);
            if (reviewOpt.isEmpty()) {
                throw new RuntimeException("Review not found");
            }

            Review review = reviewOpt.get();

            // Verify user owns the review or is admin
            if (!review.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
                throw new RuntimeException("You can only delete your own reviews");
            }

            reviewRepository.delete(review);
            logger.info("✅ Review deleted successfully: {}", reviewId);

        } catch (Exception e) {
            logger.error("❌ Error deleting review: {}", e.getMessage());
            throw e;
        }
    }

    public List<Review> getUserReviews(Long userId) {
        return reviewRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }
}