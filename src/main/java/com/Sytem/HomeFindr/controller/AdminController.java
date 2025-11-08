package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Role;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.UserRepository;
import com.Sytem.HomeFindr.service.EmailService;
import com.Sytem.HomeFindr.service.MessageService;
import com.Sytem.HomeFindr.service.UserService;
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
import java.util.List;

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
        model.addAttribute("currentUser", currentUser); // ← THIS WAS MISSING!
        model.addAttribute("pendingOwners", pendingOwners);
        model.addAttribute("unreadCount", unreadCount);
        model.addAttribute("totalUsers", totalUsers); // ← THIS WAS MISSING!
        model.addAttribute("approvedOwners", approvedOwners); // ← THIS WAS MISSING!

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

            Path imagePath = Paths.get("D:\\HomeFindr\\RegisterImageUpload").resolve(user.getLicenseImage());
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