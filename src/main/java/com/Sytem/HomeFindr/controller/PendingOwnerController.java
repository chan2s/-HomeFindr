package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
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

@Controller
@RequestMapping("/pending")
public class PendingOwnerController {

    private static final Logger logger = LoggerFactory.getLogger(PendingOwnerController.class);

    @Autowired
    private UserService userService;

    /**
     * Pending Owner Dashboard - Shows their own status and license info
     */
    @GetMapping("/dashboard")
    public String pendingOwnerDashboard(Model model) {
        try {
            // Get current logged-in user
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            logger.info("Pending owner accessing dashboard: {}", currentUsername);

            // Get current user details
            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            model.addAttribute("user", currentUser);
            model.addAttribute("message", "Wait for the admin to confirm your account");

            logger.info("Pending owner {} viewing dashboard", currentUser.getEmail());
            return "pending/dashboard";

        } catch (Exception e) {
            logger.error("Error loading pending owner dashboard: {}", e.getMessage());
            model.addAttribute("error", "Error loading dashboard");
            return "pending/dashboard";
        }
    }

    /**
     * View own license image - FOR PENDING OWNERS THEMSELVES
     */
    @GetMapping("/license")
    public String viewOwnLicense(Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            model.addAttribute("user", currentUser);
            return "pending/license";

        } catch (Exception e) {
            logger.error("Error loading license page: {}", e.getMessage());
            model.addAttribute("error", "Error loading license information");
            return "pending/license";
        }
    }

    /**
     * Serve license image for pending owner (their own license)
     */
    @GetMapping("/my-license")
    @ResponseBody
    public ResponseEntity<byte[]> viewMyLicenseImage() {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            if (currentUser.getLicenseImage() == null) {
                return ResponseEntity.notFound().build();
            }

            // Use the upload directory from your properties
            Path imagePath = Paths.get("D:\\HomeFindr\\RegisterImageUpload\\licenses")
                    .resolve(currentUser.getLicenseImage());

            if (!Files.exists(imagePath)) {
                logger.warn("License image file not found: {}", imagePath);
                return ResponseEntity.notFound().build();
            }

            byte[] imageBytes = Files.readAllBytes(imagePath);

            // Determine content type
            String contentType = Files.probeContentType(imagePath);
            if (contentType == null) {
                contentType = "image/jpeg"; // default
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(imageBytes);

        } catch (Exception e) {
            logger.error("Error loading license image for current user: {}", e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * Update own license image
     */
    @PostMapping("/update-license")
    public String updateOwnLicense(@RequestParam("licenseImage") MultipartFile licenseImage,
            RedirectAttributes redirectAttributes) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            // Update license image
            User updatedUser = userService.updateUserProfile(currentUser.getId(), currentUser.getFullName(),
                    licenseImage);

            redirectAttributes.addFlashAttribute("success", "License image updated successfully!");
            logger.info("Pending owner {} updated their license image", updatedUser.getEmail());

        } catch (Exception e) {
            logger.error("Error updating license image: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to update license image: " + e.getMessage());
        }

        return "redirect:/pending/license";
    }
}