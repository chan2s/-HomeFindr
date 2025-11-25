package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Review;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.ReviewService;
import com.Sytem.HomeFindr.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

@Controller
@RequestMapping("/guest/reviews")
public class ReviewController {

    private static final Logger logger = LoggerFactory.getLogger(ReviewController.class);

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private UserService userService;

    // Show review form for a completed booking
    @GetMapping("/create/{bookingId}")
    public String showReviewForm(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long bookingId,
            Model model,
            RedirectAttributes redirectAttributes) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // Check if user can review this booking
            boolean canReview = reviewService.canUserReviewBooking(bookingId, user.getId());
            if (!canReview) {
                redirectAttributes.addFlashAttribute("error",
                        "You cannot review this booking. It may not be completed, already reviewed, or doesn't belong to you.");
                return "redirect:/guest/bookings";
            }

            // Check if review already exists
            Optional<Review> existingReview = reviewService.getReviewByBookingId(bookingId);
            if (existingReview.isPresent()) {
                model.addAttribute("review", existingReview.get());
                model.addAttribute("isEdit", true);
            } else {
                model.addAttribute("isEdit", false);
            }

            model.addAttribute("user", user);
            model.addAttribute("bookingId", bookingId);

            return "guest/review-form";

        } catch (Exception e) {
            logger.error("ERROR in showReviewForm: ", e);
            redirectAttributes.addFlashAttribute("error", "Unable to load review form: " + e.getMessage());
            return "redirect:/guest/bookings";
        }
    }

    // Submit a new review
    @PostMapping("/submit/{bookingId}")
    public String submitReview(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long bookingId,
            @RequestParam Integer rating,
            @RequestParam String comment,
            RedirectAttributes redirectAttributes) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // Validate inputs
            if (rating == null || rating < 1 || rating > 5) {
                redirectAttributes.addFlashAttribute("error", "Please provide a valid rating (1-5 stars)");
                return "redirect:/guest/reviews/create/" + bookingId;
            }

            if (comment == null || comment.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Please provide a review comment");
                return "redirect:/guest/reviews/create/" + bookingId;
            }

            // Submit the review
            Review review = reviewService.submitReview(bookingId, rating, comment.trim(), user);

            redirectAttributes.addFlashAttribute("success",
                    "Thank you for your review! It has been submitted and is pending approval.");
            return "redirect:/guest/bookings";

        } catch (Exception e) {
            logger.error("ERROR in submitReview: ", e);
            redirectAttributes.addFlashAttribute("error", "Failed to submit review: " + e.getMessage());
            return "redirect:/guest/reviews/create/" + bookingId;
        }
    }

    // Update an existing review
    @PostMapping("/update/{reviewId}")
    public String updateReview(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long reviewId,
            @RequestParam Integer rating,
            @RequestParam String comment,
            RedirectAttributes redirectAttributes) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // Validate inputs
            if (rating == null || rating < 1 || rating > 5) {
                redirectAttributes.addFlashAttribute("error", "Please provide a valid rating (1-5 stars)");
                return "redirect:/guest/bookings";
            }

            if (comment == null || comment.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Please provide a review comment");
                return "redirect:/guest/bookings";
            }

            // Update the review
            Review review = reviewService.updateReview(reviewId, rating, comment.trim(), user);

            redirectAttributes.addFlashAttribute("success", "Review updated successfully!");
            return "redirect:/guest/bookings";

        } catch (Exception e) {
            logger.error("ERROR in updateReview: ", e);
            redirectAttributes.addFlashAttribute("error", "Failed to update review: " + e.getMessage());
            return "redirect:/guest/bookings";
        }
    }

    // Delete a review
    @PostMapping("/delete/{reviewId}")
    public String deleteReview(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long reviewId,
            RedirectAttributes redirectAttributes) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // Delete the review
            reviewService.deleteReview(reviewId, user);

            redirectAttributes.addFlashAttribute("success", "Review deleted successfully!");
            return "redirect:/guest/bookings";

        } catch (Exception e) {
            logger.error("ERROR in deleteReview: ", e);
            redirectAttributes.addFlashAttribute("error", "Failed to delete review: " + e.getMessage());
            return "redirect:/guest/bookings";
        }
    }

    // View user's reviews
    @GetMapping("/my-reviews")
    public String viewMyReviews(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            var reviews = reviewService.getUserReviews(user.getId());
            model.addAttribute("user", user);
            model.addAttribute("reviews", reviews);

            return "guest/my-reviews";

        } catch (Exception e) {
            logger.error("ERROR in viewMyReviews: ", e);
            model.addAttribute("error", "Unable to load reviews: " + e.getMessage());
            return "error";
        }
    }

    // Helper method to get User entity from UserDetails
    private User getUserFromUserDetails(UserDetails userDetails) {
        if (userDetails == null) {
            return null;
        }
        Optional<User> userOptional = userService.findByEmail(userDetails.getUsername());
        return userOptional.orElse(null);
    }
}