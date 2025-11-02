package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Role;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserService.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${file.upload-dir}")
    private String uploadDir;

    public User updateUser(User user) {
        return userRepository.save(user);
    }

    // Add other missing methods you might need
    // public User findByEmail(String email) {
    // return userRepository.findByEmail(email).orElse(null);
    // }
    @Transactional
    public User registerUser(User user, MultipartFile licenseImage) throws IOException {
        logger.info("=== Starting user registration ===");
        logger.info("Email: {}", user.getEmail());

        // ✅ Prevent duplicate emails
        if (userRepository.findByEmail(user.getEmail()).isPresent()) {
            logger.error("Email already exists: {}", user.getEmail());
            throw new IllegalArgumentException("Email already exists!");
        }

        // ✅ Validate password is not null or empty
        if (user.getPassword() == null || user.getPassword().trim().isEmpty()) {
            logger.error("Password cannot be null or empty");
            throw new IllegalArgumentException("Password is required!");
        }

        // ✅ Encode password before saving
        String encodedPassword = passwordEncoder.encode(user.getPassword());
        user.setPassword(encodedPassword);
        logger.info("Password encoded successfully");

        // ✅ Handle license image upload
        if (licenseImage != null && !licenseImage.isEmpty()) {
            logger.info("Processing license image upload");
            String fileName = UUID.randomUUID() + "_" + licenseImage.getOriginalFilename();

            // Create absolute path
            Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();

            // Create directory if it doesn't exist
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
                logger.info("Created upload directory: {}", uploadPath);
            }

            // Validate file size (optional - max 5MB)
            if (licenseImage.getSize() > 5 * 1024 * 1024) {
                throw new IllegalArgumentException("License image size must be less than 5MB");
            }

            // Validate file type (optional)
            String contentType = licenseImage.getContentType();
            if (contentType != null && !contentType.startsWith("image/")) {
                throw new IllegalArgumentException("Only image files are allowed for license upload");
            }

            // Save file
            Path filePath = uploadPath.resolve(fileName);
            Files.copy(licenseImage.getInputStream(), filePath);
            logger.info("License image saved: {}", filePath);

            user.setLicenseImage(fileName);
            user.setRole(Role.PENDING_OWNER);
            logger.info("User role set to PENDING_OWNER");
        } else {
            logger.info("No license image provided, setting role to GUEST");
            user.setLicenseImage(null);
            user.setRole(Role.GUEST);
        }

        // ✅ Disable until verified
        user.setEnabled(false);
        logger.info("User enabled set to false (pending verification)");

        // ✅ Save user and flush immediately
        logger.info("Attempting to save user to database...");
        User savedUser = userRepository.saveAndFlush(user);
        logger.info("User saved successfully! ID: {}", savedUser.getId());
        logger.info("=== User registration completed ===");

        return savedUser;
    }

    /**
     * Find user by email
     */
    public Optional<User> findByEmail(String email) {
        logger.debug("Finding user by email: {}", email);
        return userRepository.findByEmail(email);
    }

    /**
     * Enable user account (after verification)
     */
    @Transactional
    public void enableUser(User user) {
        logger.info("Enabling user account: {}", user.getEmail());
        user.setEnabled(true);
        userRepository.save(user);
        logger.info("User account enabled: {}", user.getEmail());
    }

    /**
     * Update user role
     */
    @Transactional
    public void updateUserRole(Long id, Role newRole) {
        logger.info("Updating user role for ID: {} to {}", id, newRole);
        userRepository.findById(id).ifPresent(user -> {
            user.setRole(newRole);
            userRepository.save(user);
            logger.info("User role updated successfully for: {}", user.getEmail());
        });
    }

    /**
     * Get all pending owners
     */
    public Iterable<User> getAllPendingOwners() {
        logger.debug("Fetching all pending owners");
        return userRepository.findByRole(Role.PENDING_OWNER);
    }

    /**
     * Verify user credentials for login
     */
    public boolean verifyUserCredentials(String email, String rawPassword) {
        logger.debug("Verifying credentials for: {}", email);
        Optional<User> userOptional = userRepository.findByEmail(email);

        if (userOptional.isPresent()) {
            User user = userOptional.get();
            boolean passwordMatches = passwordEncoder.matches(rawPassword, user.getPassword());
            logger.debug("Password match result for {}: {}", email, passwordMatches);
            return passwordMatches;
        }

        logger.debug("User not found for email: {}", email);
        return false;
    }

    /**
     * Change user password
     */
    @Transactional
    public boolean changePassword(String email, String oldPassword, String newPassword) {
        logger.info("Changing password for: {}", email);
        Optional<User> userOptional = userRepository.findByEmail(email);

        if (userOptional.isPresent()) {
            User user = userOptional.get();

            // Verify old password
            if (passwordEncoder.matches(oldPassword, user.getPassword())) {
                // Encode and set new password
                user.setPassword(passwordEncoder.encode(newPassword));
                userRepository.save(user);
                logger.info("Password changed successfully for: {}", email);
                return true;
            } else {
                logger.warn("Old password verification failed for: {}", email);
                return false;
            }
        }

        logger.warn("User not found for password change: {}", email);
        return false;
    }

    /**
     * Check if email exists
     */
    public boolean emailExists(String email) {
        return userRepository.findByEmail(email).isPresent();
    }

    /**
     * Get user by ID
     */
    public Optional<User> findById(Long id) {
        return userRepository.findById(id);
    }

    /**
     * Update user profile (without password change)
     */
    @Transactional
    public User updateUserProfile(Long id, String fullName, MultipartFile licenseImage) throws IOException {
        logger.info("Updating profile for user ID: {}", id);

        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found with ID: " + id));

        // Update full name
        if (fullName != null && !fullName.trim().isEmpty()) {
            user.setFullName(fullName.trim());
        }

        // Handle license image update if provided
        if (licenseImage != null && !licenseImage.isEmpty()) {
            logger.info("Updating license image for user: {}", user.getEmail());

            // Delete old license image if exists
            if (user.getLicenseImage() != null) {
                Path oldImagePath = Paths.get(uploadDir).resolve(user.getLicenseImage()).toAbsolutePath();
                try {
                    Files.deleteIfExists(oldImagePath);
                    logger.info("Deleted old license image: {}", oldImagePath);
                } catch (IOException e) {
                    logger.warn("Failed to delete old license image: {}", e.getMessage());
                }
            }

            // Save new license image
            String fileName = UUID.randomUUID() + "_" + licenseImage.getOriginalFilename();
            Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();

            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            Path filePath = uploadPath.resolve(fileName);
            Files.copy(licenseImage.getInputStream(), filePath);
            user.setLicenseImage(fileName);

            // If user was GUEST and now uploading license, set to PENDING_OWNER
            if (user.getRole() == Role.GUEST) {
                user.setRole(Role.PENDING_OWNER);
                logger.info("User role updated from GUEST to PENDING_OWNER");
            }
        }

        User updatedUser = userRepository.save(user);
        logger.info("Profile updated successfully for user: {}", updatedUser.getEmail());

        return updatedUser;

    }

}