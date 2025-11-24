package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.*;
import com.Sytem.HomeFindr.repository.UserRepository;
import com.Sytem.HomeFindr.repository.PromotionRepository;
import com.Sytem.HomeFindr.service.EmailService;
import com.Sytem.HomeFindr.service.MessageService;
import com.Sytem.HomeFindr.service.UserService;
import com.Sytem.HomeFindr.service.PropertyService;
import com.Sytem.HomeFindr.service.PromotionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private static final Logger logger = LoggerFactory.getLogger(AdminController.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private PromotionRepository promotionRepository;

    @Autowired
    private PromotionService promotionService;

    /**
     * Admin Dashboard - Shows all pending owner accounts
     */
    @GetMapping("/dashboard")
    public String dashboard(Model model, Authentication authentication) {
        logger.info("Admin accessing dashboard");

        List<User> pendingOwners = userRepository.findByRole(Role.PENDING_OWNER);

        // Get current user for unread count and template
        String email = authentication.getName();
        User currentUser = userService.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());

        // Get additional statistics for the dashboard
        long totalUsers = userRepository.count();
        long approvedOwners = userRepository.findByRole(Role.OWNER).size();

        // Add ALL required attributes to the model
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("pendingOwners", pendingOwners);
        model.addAttribute("unreadCount", unreadCount);
        model.addAttribute("totalUsers", totalUsers);
        model.addAttribute("approvedOwners", approvedOwners);

        logger.info("Found {} pending owners, {} total users, {} approved owners",
                pendingOwners.size(), totalUsers, approvedOwners);
        return "admin/dashboard";
    }

    /**
     * Pending Owners Management Page
     */
    @GetMapping("/pending")
    public String showPendingOwners(Model model, Authentication authentication) {
        logger.info("Admin accessing pending owners page");

        List<User> pendingOwners = userRepository.findByRole(Role.PENDING_OWNER);

        // Get current user for unread count
        String email = authentication.getName();
        User currentUser = userService.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());

        // Add currentUser to model for this page too
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("pendingOwners", pendingOwners);
        model.addAttribute("unreadCount", unreadCount);

        logger.info("Found {} pending owners", pendingOwners.size());
        return "admin/pending";
    }

    /**
     * View license image for a pending owner
     */
    @GetMapping("/pending/{id}/license")
    @ResponseBody
    public ResponseEntity<byte[]> viewLicenseImage(@PathVariable Long id) {
        try {
            logger.info("Admin attempting to view license for user ID: {}", id);

            User user = userRepository.findById(id)
                    .orElseThrow(() -> {
                        logger.error("User not found with ID: {}", id);
                        return new IllegalArgumentException("User not found");
                    });

            logger.info("Found user: {} with license: {}", user.getEmail(), user.getLicenseImage());

            if (user.getLicenseImage() == null) {
                logger.warn("No license image for user: {}", user.getEmail());
                return ResponseEntity.notFound().build();
            }

            // Use the dedicated license directory
            Path imagePath = Paths.get("D:\\HomeFindr\\RegisterImageUpload\\licenses").resolve(user.getLicenseImage());
            logger.info("Looking for license image at: {}", imagePath);

            if (!Files.exists(imagePath)) {
                logger.error("License image file not found: {}", imagePath);
                return ResponseEntity.notFound().build();
            }

            byte[] imageBytes = Files.readAllBytes(imagePath);
            logger.info("Successfully loaded license image, size: {} bytes", imageBytes.length);

            String contentType = Files.probeContentType(imagePath);
            if (contentType == null) {
                contentType = "image/jpeg";
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(imageBytes);

        } catch (Exception e) {
            logger.error("Error loading license image for user {}: {}", id, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * Update license image for a pending owner
     */
    @PostMapping("/pending/{id}/update-license")
    public String updateLicenseImage(@PathVariable Long id,
            @RequestParam("licenseImage") MultipartFile licenseImage,
            RedirectAttributes redirectAttributes) {
        try {
            User user = userRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            User updatedUser = userService.updateUserProfile(id, user.getFullName(), licenseImage);
            redirectAttributes.addFlashAttribute("success", "License image updated successfully!");
            logger.info("License image updated for user: {}", updatedUser.getEmail());

        } catch (Exception e) {
            logger.error("Error updating license image for user {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to update license image: " + e.getMessage());
        }

        return "redirect:/admin/pending";
    }

    /**
     * Approve a pending owner - Changes role to OWNER
     */
    @PostMapping("/approve/{id}")
    public String approveOwner(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        logger.info("Approving user with ID: {}", id);

        try {
            User user = userRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            if (user.getRole() != Role.PENDING_OWNER) {
                redirectAttributes.addFlashAttribute("error", "User is not a pending owner");
                return "redirect:/admin/pending";
            }

            // Change role to OWNER
            user.setRole(Role.OWNER);
            user.setEnabled(true);
            userRepository.save(user);

            logger.info("User {} approved successfully as OWNER", user.getEmail());

            // ✅ Send approval email
            try {
                emailService.sendApprovalEmail(user.getEmail(), user.getFullName());
                logger.info("Approval email sent to: {}", user.getEmail());
                redirectAttributes.addFlashAttribute("success",
                        "User approved successfully as OWNER! Approval email sent.");
            } catch (Exception emailException) {
                logger.error("Failed to send approval email to {}: {}",
                        user.getEmail(), emailException.getMessage());
                redirectAttributes.addFlashAttribute("success",
                        "User approved successfully as OWNER! (Email notification failed)");
            }

        } catch (Exception e) {
            logger.error("Error approving user: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to approve user: " + e.getMessage());
        }

        return "redirect:/admin/pending";
    }

    /**
     * Reject a pending owner - Changes role to GUEST
     */
    @PostMapping("/reject/{id}")
    public String rejectOwner(@PathVariable Long id,
            @RequestParam(value = "rejectionReason", required = false) String rejectionReason,
            RedirectAttributes redirectAttributes) {
        logger.info("Rejecting user with ID: {}", id);

        try {
            User user = userRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            if (user.getRole() != Role.PENDING_OWNER) {
                redirectAttributes.addFlashAttribute("error", "User is not a pending owner");
                return "redirect:/admin/pending";
            }

            // Change role to GUEST
            user.setRole(Role.GUEST);
            user.setEnabled(true);
            userRepository.save(user);

            logger.info("User {} rejected and set to GUEST", user.getEmail());

            // ✅ Send rejection email
            try {
                emailService.sendRejectionEmail(user.getEmail(), user.getFullName(), rejectionReason);
                logger.info("Rejection email sent to: {}", user.getEmail());
                redirectAttributes.addFlashAttribute("success",
                        "User rejected and set to GUEST! Rejection email sent.");
            } catch (Exception emailException) {
                logger.error("Failed to send rejection email to {}: {}",
                        user.getEmail(), emailException.getMessage());
                redirectAttributes.addFlashAttribute("success",
                        "User rejected and set to GUEST! (Email notification failed)");
            }

        } catch (Exception e) {
            logger.error("Error rejecting user: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to reject user: " + e.getMessage());
        }

        return "redirect:/admin/pending";
    }

    /**
     * Delete a user completely
     */
    @PostMapping("/delete/{id}")
    public String deleteUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        logger.info("Deleting user with ID: {}", id);

        try {
            userRepository.deleteById(id);
            logger.info("User deleted successfully");
            redirectAttributes.addFlashAttribute("success", "User deleted successfully!");

        } catch (Exception e) {
            logger.error("Error deleting user: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to delete user");
        }

        return "redirect:/admin/dashboard";
    }

    /**
     * View all users
     */
    @GetMapping("/users")
    public String viewAllUsers(Model model, Authentication authentication) {
        List<User> allUsers = userRepository.findAll();

        // Get current user for unread count
        String email = authentication.getName();
        User currentUser = userService.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());

        model.addAttribute("currentUser", currentUser);
        model.addAttribute("users", allUsers);
        model.addAttribute("unreadCount", unreadCount);
        return "admin/all-users";
    }

    /**
     * Admin Properties Management - Shows all properties with promotions
     */
    @GetMapping("/properties")
    public String manageProperties(Model model, Authentication authentication) {
        logger.info("Admin accessing properties management page");

        try {
            // Get all properties
            List<Property> allProperties = propertyService.getAllProperties();

            // Get current user for unread count
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());

            // Create a map to store promotions for each property
            Map<Long, List<Promotion>> propertyPromotionsMap = new HashMap<>();

            // Format image URLs for display and load promotions
            for (Property property : allProperties) {
                // Format main image URL
                if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                    if (!property.getMainImageUrl().startsWith("/owner/properties/image/")) {
                        property.setMainImageUrl("/owner/properties/image/" + property.getMainImageUrl());
                    }
                }

                // Load active promotions for each property
                List<Promotion> activePromotions = promotionRepository.findActivePromotionsByProperty(
                        property.getId(), LocalDate.now());
                propertyPromotionsMap.put(property.getId(), activePromotions);
            }

            // Add attributes to model
            model.addAttribute("currentUser", currentUser);
            model.addAttribute("properties", allProperties);
            model.addAttribute("propertyPromotionsMap", propertyPromotionsMap);
            model.addAttribute("unreadCount", unreadCount);
            model.addAttribute("totalProperties", allProperties.size());
            model.addAttribute("activeProperties", allProperties.stream().filter(Property::isAvailable).count());
            model.addAttribute("inactiveProperties", allProperties.stream().filter(p -> !p.isAvailable()).count());

            logger.info("Loaded {} properties for admin management", allProperties.size());
            return "admin/properties";

        } catch (Exception e) {
            logger.error("Error loading properties for admin: {}", e.getMessage());
            model.addAttribute("error", "Failed to load properties: " + e.getMessage());
            return "admin/properties";
        }
    }

    /**
     * Set property status (Active/Inactive)
     */
    @PostMapping("/properties/{id}/status")
    public String setPropertyStatus(@PathVariable Long id,
            @RequestParam boolean active,
            @RequestParam(required = false) String reason,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {
        logger.info("Admin setting property {} status to: {}", id, active ? "ACTIVE" : "INACTIVE");

        try {
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            Property property = propertyService.getPropertyById(id);
            if (property == null) {
                redirectAttributes.addFlashAttribute("error", "Property not found with ID: " + id);
                return "redirect:/admin/properties";
            }

            if (active) {
                // Activate property
                property.setAvailable(true);
                property.setStatus("ACTIVE");
                propertyService.updateProperty(id, property);

                logger.info("Property {} activated by admin {}", id, currentUser.getEmail());
                redirectAttributes.addFlashAttribute("success",
                        "Property '" + property.getTitle() + "' has been activated successfully!");
            } else {
                // Deactivate property
                property.setAvailable(false);
                String statusReason = "INACTIVE - " + (reason != null ? reason : "Admin decision");
                property.setStatus(statusReason);
                propertyService.updateProperty(id, property);

                logger.info("Property {} deactivated by admin {}. Reason: {}",
                        id, currentUser.getEmail(), reason);

                // ✅ Send email notification to property owner
                try {
                    sendPropertyDeactivationEmail(property, reason);
                    logger.info("Deactivation email sent to property owner: {}", property.getOwner().getEmail());
                    redirectAttributes.addFlashAttribute("success",
                            "Property '" + property.getTitle() + "' has been deactivated. Reason: " +
                                    (reason != null ? reason : "Violation detected")
                                    + " - Notification email sent to owner.");
                } catch (Exception emailException) {
                    logger.error("Failed to send deactivation email to {}: {}",
                            property.getOwner().getEmail(), emailException.getMessage());
                    redirectAttributes.addFlashAttribute("success",
                            "Property '" + property.getTitle() + "' has been deactivated. Reason: " +
                                    (reason != null ? reason : "Violation detected") + " (Email notification failed)");
                }
            }

        } catch (Exception e) {
            logger.error("Error updating property status for ID {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to update property status: " + e.getMessage());
        }

        return "redirect:/admin/properties";
    }

    /**
     * Send property deactivation email to owner
     */
    private void sendPropertyDeactivationEmail(Property property, String reason) {
        String ownerEmail = property.getOwner().getEmail();
        String ownerName = property.getOwner().getFullName();
        String propertyTitle = property.getTitle();
        String propertyType = property.getPropertyType().getDisplayName();

        String subject = "🚫 Important: Your Property Has Been Deactivated - HomeFindr";

        String message = "Dear " + ownerName + ",\n\n"
                + "We are writing to inform you that your property listing has been deactivated by our admin team.\n\n"
                + "Property Details:\n"
                + "• Property: " + propertyTitle + "\n"
                + "• Type: " + propertyType + "\n"
                + "• Location: " + property.getCity() + ", " + property.getLocation() + "\n\n";

        if (reason != null && !reason.trim().isEmpty()) {
            message += "Reason for Deactivation:\n"
                    + reason + "\n\n";
        } else {
            message += "Reason for Deactivation:\n"
                    + "Violation of platform terms and conditions\n\n";
        }

        message += "What this means:\n"
                + "• Your property is no longer visible to guests\n"
                + "• No new bookings can be made for this property\n"
                + "• Existing bookings remain unaffected\n"
                + "• You can contact support to appeal this decision\n\n"
                + "If you believe this was a mistake or have any questions, please contact our support team immediately.\n\n"
                + "Best regards,\n"
                + "HomeFindr Admin Team";

        // Create and send email
        org.springframework.mail.SimpleMailMessage mail = new org.springframework.mail.SimpleMailMessage();
        mail.setTo(ownerEmail);
        mail.setSubject(subject);
        mail.setText(message);

        // Use the existing mailSender from EmailService
        try {
            // Since we can't directly access mailSender from EmailService, we'll need to
            // modify EmailService
            // For now, we'll use a direct approach. You might want to add this method to
            // your EmailService
            emailService.sendPropertyDeactivationEmail(ownerEmail, ownerName, propertyTitle, propertyType, reason,
                    property.getCity(), property.getLocation());
        } catch (Exception e) {
            logger.error("Failed to send property deactivation email: {}", e.getMessage());
            throw new RuntimeException("Failed to send deactivation email", e);
        }
    }

    /**
     * Delete property completely
     */
    @PostMapping("/properties/{id}/delete")
    public String deleteProperty(@PathVariable Long id,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {
        logger.info("Admin deleting property with ID: {}", id);

        try {
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            Property property = propertyService.getPropertyById(id);
            if (property == null) {
                redirectAttributes.addFlashAttribute("error", "Property not found with ID: " + id);
                return "redirect:/admin/properties";
            }

            propertyService.deleteProperty(id);

            logger.info("Property {} deleted by admin {}", id, currentUser.getEmail());
            redirectAttributes.addFlashAttribute("success",
                    "Property '" + property.getTitle() + "' has been deleted successfully!");

        } catch (Exception e) {
            logger.error("Error deleting property {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to delete property: " + e.getMessage());
        }

        return "redirect:/admin/properties";
    }

    /**
     * View property details - FIXED: Properly handle multiple images from
     * comma-separated string
     */
    @GetMapping("/properties/{id}")
    public String getPropertyDetails(@PathVariable Long id, Model model, Authentication authentication) {
        logger.info("Admin viewing property details for ID: {}", id);

        try {
            Property property = propertyService.getPropertyById(id);
            if (property == null) {
                model.addAttribute("error", "Property not found with ID: " + id);
                return "admin/property-details";
            }

            // Get current user for unread count
            String email = authentication.getName();
            User currentUser = userService.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());

            // Get active promotions for this property
            List<Promotion> activePromotions = promotionService.findActivePromotionsByPropertyId(id);

            // FIXED: Use the PropertyController endpoint for images (same as guest
            // template)
            List<String> formattedImageUrls = new ArrayList<>();

            // Add main image with PropertyController endpoint
            if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                String mainImageUrl = property.getMainImageUrl();
                // Use PropertyController endpoint: /owner/properties/image/{filename}
                if (!mainImageUrl.startsWith("/owner/properties/image/") && !mainImageUrl.startsWith("http")) {
                    formattedImageUrls.add("/owner/properties/image/" + mainImageUrl);
                } else {
                    formattedImageUrls.add(mainImageUrl);
                }
            }

            // Handle additional images from comma-separated string
            if (property.getImageUrls() != null && !property.getImageUrls().isEmpty()) {
                String[] imageUrls = property.getImageUrls().split(",");
                for (String imageUrl : imageUrls) {
                    String trimmedUrl = imageUrl.trim();
                    if (!trimmedUrl.isEmpty()) {
                        // Use PropertyController endpoint for each image
                        if (!trimmedUrl.startsWith("/owner/properties/image/") && !trimmedUrl.startsWith("http")) {
                            formattedImageUrls.add("/owner/properties/image/" + trimmedUrl);
                        } else {
                            formattedImageUrls.add(trimmedUrl);
                        }
                    }
                }
            }

            // Debug logging
            logger.info("Property {} - Main Image URL: {}", property.getId(), property.getMainImageUrl());
            logger.info("Property {} - Image URLs: {}", property.getId(), property.getImageUrls());
            logger.info("Property {} - Formatted Image URLs: {}", property.getId(), formattedImageUrls);

            model.addAttribute("currentUser", currentUser);
            model.addAttribute("property", property);
            model.addAttribute("activePromotions", activePromotions);
            model.addAttribute("unreadCount", unreadCount);
            model.addAttribute("formattedImageUrls", formattedImageUrls);

            logger.info("Loaded property details for: {} with {} active promotions and {} images",
                    property.getTitle(), activePromotions.size(), formattedImageUrls.size());
            return "admin/property-details";

        } catch (Exception e) {
            logger.error("Error loading property details for ID {}: {}", id, e.getMessage());
            model.addAttribute("error", "Failed to load property details: " + e.getMessage());
            return "admin/property-details";
        }
    }

    /**
     * Debug endpoint to check pending owners
     */
    @GetMapping("/debug/pending")
    @ResponseBody
    public String debugPendingOwners() {
        List<User> pendingOwners = userRepository.findByRole(Role.PENDING_OWNER);

        StringBuilder result = new StringBuilder();
        result.append("<h3>Debug: Pending Owners</h3>");
        result.append("<p>Total Pending Owners: ").append(pendingOwners.size()).append("</p>");

        if (pendingOwners.isEmpty()) {
            result.append("<p style='color: orange;'>No pending owners found!</p>");
        }

        for (User user : pendingOwners) {
            result.append("<div style='border: 1px solid #ccc; padding: 10px; margin: 10px;'>");
            result.append("<p><strong>ID:</strong> ").append(user.getId()).append("</p>");
            result.append("<p><strong>Email:</strong> ").append(user.getEmail()).append("</p>");
            result.append("<p><strong>Full Name:</strong> ").append(user.getFullName()).append("</p>");
            result.append("<p><strong>License Image:</strong> ").append(user.getLicenseImage()).append("</p>");
            if (user.getLicenseImage() != null) {
                result.append("<p><strong>License URL:</strong> <a href='/admin/pending/")
                        .append(user.getId()).append("/license' target='_blank'>View License</a></p>");
            }
            result.append("</div>");
        }

        return result.toString();
    }
}