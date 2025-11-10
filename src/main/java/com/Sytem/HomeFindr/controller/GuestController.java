package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Promotion;
import com.Sytem.HomeFindr.service.PropertyService;
import com.Sytem.HomeFindr.service.UserService;
import com.Sytem.HomeFindr.service.BookingService;
import com.Sytem.HomeFindr.service.PromotionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/guest")
public class GuestController {

    private static final Logger logger = LoggerFactory.getLogger(GuestController.class);

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private UserService userService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PromotionService promotionService;

    @Value("${file.upload-dir}")
    private String uploadDir;

    // Guest Dashboard - FIXED IMAGE DISPLAY
    @GetMapping("/dashboard")
    public String guestDashboard(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        try {
            logger.info("=== ACCESSING GUEST DASHBOARD ===");

            if (userDetails == null) {
                logger.error("UserDetails is null - user not authenticated");
                return "redirect:/login?error=not_authenticated";
            }

            logger.info("Spring Security User: {}", userDetails.getUsername());

            // Get the actual User entity from the database
            Optional<User> userOptional = userService.findByEmail(userDetails.getUsername());
            if (userOptional.isEmpty()) {
                logger.error("User not found in database: {}", userDetails.getUsername());
                return "redirect:/login?error=user_not_found";
            }

            User user = userOptional.get();
            logger.info("Found user in database: {} (ID: {})", user.getEmail(), user.getId());
            logger.info("User Full Name: {}", user.getFullName());

            model.addAttribute("user", user);

            // Get available properties
            List<Property> properties = propertyService.getAvailableProperties();
            logger.info("Loaded {} properties for dashboard", properties.size());

            // FIX: Process image URLs for guest dashboard
            for (Property property : properties) {
                if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                    // Ensure the URL starts with /properties/ for web access
                    if (!property.getMainImageUrl().startsWith("/properties/")) {
                        String cleanFilename = property.getMainImageUrl();
                        property.setMainImageUrl("/properties/" + cleanFilename);
                        logger.info("🖼️ Fixed image URL for property {}: {}",
                                property.getId(), property.getMainImageUrl());
                    }

                    // Verify the image file actually exists
                    String filename = property.getMainImageUrl().replace("/properties/", "");
                    Path filePath = Paths.get(uploadDir, "properties", filename);
                    boolean fileExists = Files.exists(filePath);

                    if (!fileExists) {
                        logger.warn("⚠️ Image file not found for property {}: {}", property.getId(),
                                filePath.toAbsolutePath());
                        // Keep the URL anyway - let the HTML fallback handle it
                    } else {
                        logger.info("✅ Image file exists for property {}: {}", property.getId(), filename);
                    }
                } else {
                    logger.warn("⚠️ Property {} has no main image URL", property.getId());
                }
            }

            Map<Long, Boolean> propertyPromos = properties.stream()
                    .collect(Collectors.toMap(Property::getId, p -> promotionService.hasActivePromotions(p.getId())));
            model.addAttribute("propertyPromos", propertyPromos);

            model.addAttribute("properties", properties);

            return "guest/dashboard";
        } catch (Exception e) {
            logger.error("ERROR in guestDashboard: ", e);
            model.addAttribute("error", "Unable to load dashboard. Please try again.");
            return "error";
        }
    }

    // Property Search Page - FIXED VERSION
    @GetMapping("/search")
    public String searchProperties(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        try {
            logger.info("Accessing property search page");

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            model.addAttribute("user", user);

            // Get featured properties for initial display
            List<Property> featuredProperties = propertyService.getFeaturedProperties();
            logger.info("Loaded {} featured properties", featuredProperties.size());

            // FIX: Process image URLs for search page
            for (Property property : featuredProperties) {
                if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                    if (!property.getMainImageUrl().startsWith("/properties/")) {
                        property.setMainImageUrl("/properties/" + property.getMainImageUrl());
                    }
                }
            }

            model.addAttribute("featuredProperties", featuredProperties);

            return "guest/property-search";
        } catch (Exception e) {
            logger.error("ERROR in searchProperties: ", e);
            model.addAttribute("error", "Unable to load search page. Please try again.");
            return "error";
        }
    }

    // Handle property search with filters - FIXED VERSION
    @PostMapping("/search")
    public String handlePropertySearch(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String propertyType,
            Model model) {

        try {
            logger.info("Handling property search - Location: {}, Min Price: {}, Max Price: {}, Type: {}",
                    location, minPrice, maxPrice, propertyType);

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            model.addAttribute("user", user);

            // ✅ FIXED: Use the correct search method
            List<Property> properties;
            if (location != null && !location.trim().isEmpty()) {
                // Use simple search for location
                properties = propertyService.searchProperties(location);
            } else {
                // Get all available properties
                properties = propertyService.getAvailableProperties();
            }

            // Apply additional filters manually
            List<Property> filteredProperties = properties.stream()
                    .filter(property -> {
                        boolean matches = true;

                        // Price filter
                        if (minPrice != null && property.getPricePerNight() != null) {
                            if (property.getPricePerNight().compareTo(minPrice) < 0) {
                                matches = false;
                            }
                        }
                        if (maxPrice != null && property.getPricePerNight() != null) {
                            if (property.getPricePerNight().compareTo(maxPrice) > 0) {
                                matches = false;
                            }
                        }

                        // Property type filter
                        if (propertyType != null && !propertyType.trim().isEmpty()
                                && property.getPropertyType() != null) {
                            if (!property.getPropertyType().name().equalsIgnoreCase(propertyType)) {
                                matches = false;
                            }
                        }

                        return matches;
                    })
                    .collect(Collectors.toList());

            logger.info("Found {} properties matching search criteria", filteredProperties.size());

            // FIX: Process image URLs for search results
            for (Property property : filteredProperties) {
                if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                    if (!property.getMainImageUrl().startsWith("/properties/")) {
                        property.setMainImageUrl("/properties/" + property.getMainImageUrl());
                    }
                }
            }

            model.addAttribute("properties", filteredProperties);
            model.addAttribute("searchLocation", location);
            model.addAttribute("minPrice", minPrice);
            model.addAttribute("maxPrice", maxPrice);
            model.addAttribute("propertyType", propertyType);

            return "guest/property-search";
        } catch (Exception e) {
            logger.error("ERROR in handlePropertySearch: ", e);
            model.addAttribute("error", "Search failed. Please try again.");
            return "guest/property-search";
        }
    }

    // View Property Details - FIXED VERSION WITH PROMOTIONS DEBUG
    @GetMapping("/property/{id}")
    public String viewPropertyDetails(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id, Model model) {
        try {
            logger.info("🔍 Viewing property details for property ID: {}", id);

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // ✅ FIXED: Use getPropertyWithImages to ensure all data is loaded
            Property property = propertyService.getPropertyWithImages(id);
            if (property == null || !property.getAvailable()) {
                logger.warn("❌ Property not found or not available: {}", id);
                return "redirect:/guest/search?error=Property not found";
            }

            // ✅ DEBUG: Log coordinates
            logger.info("📍 Property Coordinates - ID: {}, Lat: {}, Lng: {}, Title: {}",
                    property.getId(), property.getLatitude(), property.getLongitude(), property.getTitle());

            // ✅ FIXED: Process image URLs for property details
            if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                if (!property.getMainImageUrl().startsWith("/properties/")) {
                    property.setMainImageUrl("/properties/" + property.getMainImageUrl());
                }
            }

            // ✅ FIXED: Process all image URLs if they exist
            if (property.getImageUrls() != null && !property.getImageUrls().isEmpty()) {
                List<String> fixedImageUrls = property.getImageUrlsAsList().stream()
                        .map(url -> url.startsWith("/properties/") ? url : "/properties/" + url)
                        .toList();
                property.setImageUrlsFromList(fixedImageUrls);
            }

            model.addAttribute("user", user);
            model.addAttribute("property", property);
            model.addAttribute("today", LocalDate.now()); // Add today's date for booking form

            // ✅ FIXED: Enhanced promotions loading with debugging
            List<Promotion> activePromotions = promotionService.getCurrentlyActivePromotions(id);
            logger.info("🎯 PROMOTIONS DEBUG - Property ID: {}, Found active promotions: {}",
                    id, activePromotions.size());

            // Debug each promotion
            for (Promotion promo : activePromotions) {
                logger.info("   🎯 Promotion: {} ({}% off) - {} to {} - Active: {}",
                        promo.getTitle(),
                        promo.getDiscountPercentage(),
                        promo.getStartDate(),
                        promo.getEndDate(),
                        promo.isCurrentlyActive());
            }

            model.addAttribute("activePromotions", activePromotions);

            // ✅ Get similar properties (same city) - exclude current property
            List<Property> similarProperties = propertyService.getPropertiesByCity(property.getCity())
                    .stream()
                    .filter(p -> !p.getId().equals(id) && Boolean.TRUE.equals(p.getAvailable()))
                    .limit(4)
                    .toList();

            // ✅ FIXED: Process image URLs for similar properties
            for (Property similarProperty : similarProperties) {
                if (similarProperty.getMainImageUrl() != null && !similarProperty.getMainImageUrl().isEmpty()) {
                    if (!similarProperty.getMainImageUrl().startsWith("/properties/")) {
                        similarProperty.setMainImageUrl("/properties/" + similarProperty.getMainImageUrl());
                    }
                }
            }

            Map<Long, Boolean> similarPropertyPromos = similarProperties.stream()
                    .collect(Collectors.toMap(Property::getId, p -> promotionService.hasActivePromotions(p.getId())));
            model.addAttribute("similarPropertyPromos", similarPropertyPromos);

            logger.info("✅ Found {} similar properties", similarProperties.size());
            model.addAttribute("similarProperties", similarProperties);

            return "guest/property-details";
        } catch (Exception e) {
            logger.error("❌ ERROR in viewPropertyDetails for property {}: ", id, e);
            return "redirect:/guest/search?error=Unable to load property details";
        }
    }

    // Guest Profile Page - FIXED VERSION
    @GetMapping("/profile")
    public String viewProfile(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        try {
            logger.info("Accessing profile page");

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            model.addAttribute("user", user);
            return "guest/profile";
        } catch (Exception e) {
            logger.error("ERROR in viewProfile: ", e);
            model.addAttribute("error", "Unable to load profile. Please try again.");
            return "error";
        }
    }

    // Update Guest Profile - FIXED VERSION
    @PostMapping("/profile")
    public String updateProfile(@AuthenticationPrincipal UserDetails userDetails,
            @RequestParam String fullName,
            @RequestParam String email,
            Model model) {
        try {
            logger.info("Updating profile");

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            logger.info("New full name: {}, New email: {}", fullName, email);

            // Validate inputs
            if (fullName == null || fullName.trim().isEmpty()) {
                model.addAttribute("error", "Full name is required");
                model.addAttribute("user", user);
                return "guest/profile";
            }

            if (email == null || email.trim().isEmpty()) {
                model.addAttribute("error", "Email is required");
                model.addAttribute("user", user);
                return "guest/profile";
            }

            user.setFullName(fullName.trim());
            user.setEmail(email.trim().toLowerCase());
            User updatedUser = userService.updateUser(user);

            logger.info("Profile updated successfully for user: {}", updatedUser.getEmail());
            model.addAttribute("success", "Profile updated successfully!");
            model.addAttribute("user", updatedUser);

            return "guest/profile";
        } catch (Exception e) {
            logger.error("ERROR in updateProfile: ", e);
            model.addAttribute("error", "Failed to update profile: " + e.getMessage());
            model.addAttribute("user", userService.findByEmail(userDetails.getUsername()).orElse(null));
            return "guest/profile";
        }
    }

    // Favorites Page - FIXED VERSION
    @GetMapping("/favorites")
    public String viewFavorites(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        try {
            logger.info("Accessing favorites page");

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            model.addAttribute("user", user);
            // TODO: Implement favorites functionality
            return "guest/favorites";
        } catch (Exception e) {
            logger.error("ERROR in viewFavorites: ", e);
            model.addAttribute("error", "Unable to load favorites. Please try again.");
            return "error";
        }
    }

    // BOOKING FUNCTIONALITY

    // View all bookings for the current user
    @GetMapping("/bookings")
    public String viewBookings(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        try {
            logger.info("Accessing bookings page");

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // ✅ FIXED: Use the correct method name
            List<Booking> bookings = bookingService.getUserBookings(user.getId());
            logger.info("Found {} bookings for user {}", bookings.size(), user.getEmail());

            model.addAttribute("user", user);
            model.addAttribute("bookings", bookings);
            model.addAttribute("today", LocalDate.now());

            return "guest/bookings";
        } catch (Exception e) {
            logger.error("ERROR in viewBookings: ", e);
            model.addAttribute("error", "Unable to load bookings. Please try again.");
            return "error";
        }
    }

    // View booking details
    @GetMapping("/bookings/{bookingId}")
    public String viewBookingDetails(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long bookingId,
            Model model) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // ✅ FIXED: Use the correct method name
            Optional<Booking> bookingOpt = bookingService.getBookingById(bookingId);
            if (bookingOpt.isEmpty() || !bookingOpt.get().getUser().getId().equals(user.getId())) {
                return "redirect:/guest/bookings?error=Booking not found";
            }

            model.addAttribute("user", user);
            model.addAttribute("booking", bookingOpt.get());
            model.addAttribute("today", LocalDate.now());

            return "guest/booking-details";
        } catch (Exception e) {
            logger.error("ERROR in viewBookingDetails: ", e);
            return "redirect:/guest/bookings?error=Unable to load booking details";
        }
    }

    // Show booking creation form
    @GetMapping("/bookings/create/{propertyId}")
    public String showBookingForm(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long propertyId,
            @RequestParam(required = false) String checkIn,
            @RequestParam(required = false) String checkOut,
            @RequestParam(required = false) Integer guests,
            Model model) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            Property property = propertyService.getPropertyById(propertyId);
            if (property == null) {
                return "redirect:/guest/search?error=Property not found";
            }

            model.addAttribute("user", user);
            model.addAttribute("property", property);
            model.addAttribute("propertyId", propertyId);

            // Set default values
            if (checkIn != null)
                model.addAttribute("checkIn", checkIn);
            if (checkOut != null)
                model.addAttribute("checkOut", checkOut);
            if (guests != null)
                model.addAttribute("guests", guests);

            return "guest/create-booking";
        } catch (Exception e) {
            logger.error("ERROR in showBookingForm: ", e);
            return "redirect:/guest/search?error=Unable to load booking form";
        }
    }

    // Create a new booking
    @PostMapping("/bookings/create")
    public String createBooking(@AuthenticationPrincipal UserDetails userDetails,
            @RequestParam Long propertyId,
            @RequestParam String checkInDate,
            @RequestParam String checkOutDate,
            @RequestParam Integer numberOfGuests,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("Creating booking for property: {}, dates: {} to {}, guests: {}",
                    propertyId, checkInDate, checkOutDate, numberOfGuests);

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            LocalDate checkIn = LocalDate.parse(checkInDate);
            LocalDate checkOut = LocalDate.parse(checkOutDate);

            // ✅ FIXED: Use the correct method name
            Booking booking = bookingService.createBooking(user, propertyId, checkIn, checkOut, numberOfGuests);

            if (booking.getAppliedPromotion() != null) {
                logger.info("Promotion applied to booking {}: {}% discount (ID: {})",
                        booking.getId(), booking.getAppliedPromotion().getDiscountPercentage(),
                        booking.getAppliedPromotion().getId());
            }

            logger.info("Booking created successfully with ID: {}", booking.getId());
            redirectAttributes.addFlashAttribute("success",
                    "Booking created successfully! Your booking ID is: " + booking.getId());

            return "redirect:/guest/bookings";
        } catch (Exception e) {
            logger.error("ERROR in createBooking: ", e);
            redirectAttributes.addFlashAttribute("error",
                    "Failed to create booking: " + e.getMessage());
            return "redirect:/guest/property/" + propertyId;
        }
    }

    // Cancel a booking
    @PostMapping("/bookings/{bookingId}/cancel")
    public String cancelBooking(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long bookingId,
            RedirectAttributes redirectAttributes) {
        try {
            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            // Verify the booking belongs to the user
            // ✅ FIXED: Use the correct method name
            Optional<Booking> bookingOpt = bookingService.getBookingById(bookingId);
            if (bookingOpt.isEmpty() || !bookingOpt.get().getUser().getId().equals(user.getId())) {
                redirectAttributes.addFlashAttribute("error", "Booking not found or access denied");
                return "redirect:/guest/bookings";
            }

            // ✅ FIXED: Use the correct method name
            Booking cancelledBooking = bookingService.cancelBooking(bookingId);
            redirectAttributes.addFlashAttribute("success", "Booking cancelled successfully");

            return "redirect:/guest/bookings";
        } catch (Exception e) {
            logger.error("ERROR in cancelBooking: ", e);
            redirectAttributes.addFlashAttribute("error", "Failed to cancel booking: " + e.getMessage());
            return "redirect:/guest/bookings";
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

    // ✅ NEW: Debug endpoint to check promotions
    @GetMapping("/debug/promotions/{propertyId}")
    @ResponseBody
    public Map<String, Object> debugPromotions(@PathVariable Long propertyId) {
        Map<String, Object> response = new HashMap<>();
        try {
            List<Promotion> activePromotions = promotionService.getCurrentlyActivePromotions(propertyId);
            boolean hasPromotions = promotionService.hasActivePromotions(propertyId);

            response.put("propertyId", propertyId);
            response.put("activePromotionsCount", activePromotions.size());
            response.put("hasActivePromotions", hasPromotions);
            response.put("activePromotions", activePromotions);
            response.put("today", LocalDate.now());

            logger.info("🔍 Promotion Debug - Property ID: {}, Active Promotions: {}, Has Promotions: {}",
                    propertyId, activePromotions.size(), hasPromotions);

            // Debug each promotion
            for (Promotion promo : activePromotions) {
                logger.info("   🎯 Promotion Debug - ID: {}, Title: {}, Discount: {}%, Dates: {} to {}, Active: {}",
                        promo.getId(), promo.getTitle(), promo.getDiscountPercentage(),
                        promo.getStartDate(), promo.getEndDate(), promo.isCurrentlyActive());
            }

        } catch (Exception e) {
            response.put("error", e.getMessage());
            logger.error("Error debugging promotions: ", e);
        }
        return response;
    }

    // Debug endpoint to check property images
    @GetMapping("/debug/property-images")
    @ResponseBody
    public String debugPropertyImages() {
        try {
            List<Property> properties = propertyService.getAvailableProperties();
            StringBuilder result = new StringBuilder();
            result.append("=== PROPERTY IMAGES DEBUG ===\n");
            result.append("Total properties: ").append(properties.size()).append("\n\n");

            for (Property property : properties) {
                result.append("Property ID: ").append(property.getId()).append("\n");
                result.append("Title: ").append(property.getTitle()).append("\n");
                result.append("Main Image URL in DB: ").append(property.getMainImageUrl()).append("\n");
                result.append("Image URLs in DB: ").append(property.getImageUrls()).append("\n");

                // Check if file actually exists
                if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                    String filename = property.getMainImageUrl().replace("/properties/", "");
                    Path filePath = Paths.get(uploadDir, "properties", filename);
                    boolean exists = Files.exists(filePath);
                    result.append("File exists: ").append(exists).append("\n");
                    result.append("File path: ").append(filePath.toAbsolutePath()).append("\n");
                    result.append("Web URL: /properties/").append(filename).append("\n");
                } else {
                    result.append("No main image URL\n");
                }
                result.append("---\n");
            }

            return result.toString();
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    // Debug endpoint to check user info
    @GetMapping("/debug/user-info")
    @ResponseBody
    public String debugUserInfo(@AuthenticationPrincipal UserDetails userDetails) {
        try {
            if (userDetails == null) {
                return "❌ No authenticated user";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "❌ User not found in database for: " + userDetails.getUsername();
            }

            return String.format(
                    "✅ User Info:\n" +
                            "ID: %d\n" +
                            "Email: %s\n" +
                            "Full Name: %s\n" +
                            "Role: %s\n" +
                            "Enabled: %s",
                    user.getId(),
                    user.getEmail(),
                    user.getFullName(),
                    user.getRole(),
                    user.isEnabled());
        } catch (Exception e) {
            return "❌ Error: " + e.getMessage();
        }
    }

    // Health check endpoint
    @GetMapping("/health")
    @ResponseBody
    public String healthCheck() {
        return "Guest controller is working!";
    }

    // Test properties endpoint
    @GetMapping("/test-properties")
    @ResponseBody
    public String testProperties(@AuthenticationPrincipal UserDetails userDetails) {
        try {
            List<Property> properties = propertyService.getAvailableProperties();
            return String.format("Found %d available properties", properties.size());
        } catch (Exception e) {
            return "Error getting properties: " + e.getMessage();
        }
    }
}