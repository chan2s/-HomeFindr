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
import java.util.List;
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

    // ✅ NEW: Find admin user method
    public User findAdminUser() {
        logger.debug("Finding admin user");
        // Assuming admin has role "ADMIN" - adjust based on your role implementation
        List<User> adminUsers = userRepository.findByRole(Role.ADMIN);
        if (adminUsers.isEmpty()) {
            logger.warn("No admin user found in database");
            throw new RuntimeException("Admin user not found");
        }
        return adminUsers.get(0); // Return first admin user
    }

    // Save user with encoded password
    public User saveUser(User user) {
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        return userRepository.save(user);
    }

    // Update user
    public User updateUser(User user) {
        return userRepository.save(user);
    }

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

            // Use the dedicated license directory
            String fileName = saveLicenseImage(licenseImage);
            logger.info("License image saved with filename: {}", fileName);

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
     * Find user by ID
     */
    public User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found with id: " + id));
    }

    /**
     * Find all users
     */
    public List<User> findAllUsers() {
        return userRepository.findAll();
    }

    /**
     * Find users by role
     */
    public List<User> findByRole(Role role) {
        return userRepository.findByRole(role);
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
    public List<User> getAllPendingOwners() {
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
                Path oldImagePath = getLicenseUploadPath().resolve(user.getLicenseImage());
                try {
                    Files.deleteIfExists(oldImagePath);
                    logger.info("Deleted old license image: {}", oldImagePath);
                } catch (IOException e) {
                    logger.warn("Failed to delete old license image: {}", e.getMessage());
                }
            }

            // Save new license image using the dedicated license directory
            String fileName = saveLicenseImage(licenseImage);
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

    /**
     * Enable user by ID
     */
    public User enableUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        user.setEnabled(true);
        return userRepository.save(user);
    }

    /**
     * Disable user by ID
     */
    public User disableUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        user.setEnabled(false);
        return userRepository.save(user);
    }

    /**
     * Change user role
     */
    public User changeUserRole(Long userId, Role newRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        user.setRole(newRole);
        return userRepository.save(user);
    }

    /**
     * Delete user
     */
    public void deleteUser(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new IllegalArgumentException("User not found with id: " + userId);
        }
        userRepository.deleteById(userId);
    }

    /**
     * Update user password
     */
    public User updatePassword(Long userId, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        user.setPassword(passwordEncoder.encode(newPassword));
        return userRepository.save(user);
    }

    /**
     * Verify current password
     */
    public boolean verifyPassword(Long userId, String currentPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return passwordEncoder.matches(currentPassword, user.getPassword());
    }

    /**
     * Count users by role
     */
    public long countByRole(Role role) {
        return userRepository.countByRole(role);
    }

    /**
     * Find all enabled users
     */
    public List<User> findAllEnabledUsers() {
        return userRepository.findByEnabledTrue();
    }

    /**
     * Find all disabled users
     */
    public List<User> findAllDisabledUsers() {
        return userRepository.findByEnabledFalse();
    }

    /**
     * Search users by name or email
     */
    public List<User> searchUsers(String keyword) {
        return userRepository.findByFullNameContainingIgnoreCaseOrEmailContainingIgnoreCase(keyword, keyword);
    }

    /**
     * Check if user exists by ID
     */
    public boolean existsById(Long userId) {
        return userRepository.existsById(userId);
    }

    /**
     * Get user by ID with exception handling
     */
    public Optional<User> getUserById(Long userId) {
        return userRepository.findById(userId);
    }

    /**
     * Save license image - USES DEDICATED LICENSE DIRECTORY
     */
    private String saveLicenseImage(MultipartFile licenseImage) throws IOException {
        String licenseUploadDir = "D:\\HomeFindr\\RegisterImageUpload\\licenses";
        Path uploadPath = Paths.get(licenseUploadDir).toAbsolutePath().normalize();

        if (!Files.exists(uploadPath)) {
            Files.createDirectories(uploadPath);
            logger.info("Created license upload directory: {}", uploadPath);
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

        String fileName = UUID.randomUUID() + "_" + licenseImage.getOriginalFilename();
        Path filePath = uploadPath.resolve(fileName);
        Files.copy(licenseImage.getInputStream(), filePath);

        logger.info("License image saved to: {}", filePath);
        return fileName;
    }

    /**
     * Get the license upload path for consistency
     */
    private Path getLicenseUploadPath() {
        return Paths.get("D:\\HomeFindr\\RegisterImageUpload\\licenses").toAbsolutePath().normalize();
    }

}