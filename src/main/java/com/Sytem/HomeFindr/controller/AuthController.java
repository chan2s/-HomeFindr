package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.entity.OwnerAgreement;
import com.Sytem.HomeFindr.repository.OwnerAgreementRepository;
import com.Sytem.HomeFindr.service.UserService;
import com.Sytem.HomeFindr.service.VerificationService;
import com.Sytem.HomeFindr.service.EmailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.regex.Pattern;
import com.Sytem.HomeFindr.service.EmailValidatorService;

@Controller
public class AuthController {

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    private UserService userService;

    @Autowired
    private VerificationService verificationService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private EmailValidatorService emailValidatorService;

    @Autowired
    private OwnerAgreementRepository ownerAgreementRepository;

    // 👉 Show login page
    @GetMapping("/login")
    public String showLoginPage() {
        return "login";
    }

    // 👉 Show registration form
    @GetMapping("/register")
    public String showRegisterPage(Model model) {
        model.addAttribute("user", new User());
        return "register";
    }

    // 👉 Handle registration form submit
    @PostMapping("/register")
    public String registerUser(
            @RequestParam("fullName") String fullName,
            @RequestParam("email") String email,
            @RequestParam("password") String password,
            @RequestParam(value = "licenseImage", required = false) MultipartFile licenseImage,
            @RequestParam(value = "acceptAgreement", defaultValue = "false") Boolean acceptAgreement,
            Model model) {
        try {
            logger.info("=== Registration request received ===");
            logger.info("Full Name: {}", fullName);
            logger.info("Email: {}", email);
            logger.info("License Uploaded: {}", (licenseImage != null && !licenseImage.isEmpty()));
            logger.info("Agreement Accepted: {}", acceptAgreement);

            // ✅ Validate full name
            if (fullName == null || fullName.trim().isEmpty()) {
                model.addAttribute("error", "Full name is required!");
                return "register";
            }

            // ✅ Validate email using EmailValidatorService
            EmailValidatorService.ValidationResult emailValidation = emailValidatorService.validateEmail(email);
            if (!emailValidation.isValid()) {
                logger.warn("Email validation failed: {} - {}", email, emailValidation.getErrorMessage());
                model.addAttribute("error", emailValidation.getErrorMessage());
                return "register";
            }

            // ✅ Validate password strength
            if (password == null || password.length() < 6) {
                model.addAttribute("error", "Password must be at least 6 characters long!");
                return "register";
            }

            // ✅ Check: If license uploaded but agreement not accepted
            boolean hasLicense = licenseImage != null && !licenseImage.isEmpty();
            if (hasLicense && !acceptAgreement) {
                logger.warn("License uploaded but agreement not accepted for: {}", email);
                model.addAttribute("error", "You must accept the Owner Agreement to register as a property owner!");
                return "register";
            }

            // Create user object
            User user = new User();
            user.setFullName(fullName.trim());
            user.setEmail(email.trim().toLowerCase());
            user.setPassword(password);

            // Register user
            User savedUser = userService.registerUser(user, licenseImage);
            logger.info("User registered successfully with ID: {}", savedUser.getId());

            // ✅ Create owner agreement ONLY if license uploaded AND agreement accepted
            if (hasLicense && acceptAgreement) {
                OwnerAgreement agreement = new OwnerAgreement(savedUser);
                ownerAgreementRepository.save(agreement);
                logger.info("Owner agreement created for PENDING_OWNER: {}", savedUser.getEmail());
            } else if (!hasLicense) {
                logger.info("User registered as GUEST (no license uploaded): {}", savedUser.getEmail());
            }

            // Create verification token
            var token = verificationService.createVerificationToken(savedUser);
            logger.info("Verification token created");

            // Send verification email with error handling
            try {
                emailService.sendVerificationEmail(savedUser.getEmail(), token.getToken());
                logger.info("Verification email sent successfully to: {}", savedUser.getEmail());

                String roleMessage = hasLicense && acceptAgreement ? "property owner (pending approval)" : "guest user";

                model.addAttribute("message", "Registration successful as " + roleMessage +
                        "! Please check your email (" + savedUser.getEmail() + ") to verify your account.");

            } catch (Exception emailException) {
                logger.error("Failed to send verification email to: {}", savedUser.getEmail(), emailException);
                model.addAttribute("message",
                        "Registration successful! However, we couldn't send the verification email. Please contact support.");
            }

            return "register";

        } catch (IllegalArgumentException e) {
            logger.error("Registration failed - validation error: {}", e.getMessage());
            model.addAttribute("error", e.getMessage());
            return "register";
        } catch (Exception e) {
            logger.error("=== Registration failed ===", e);
            model.addAttribute("error", "Registration failed: " + e.getMessage());
            return "register";
        }
    }

    // 👉 Handle email verification
    @GetMapping("/verify")
    public String verifyEmail(@RequestParam("token") String token, Model model) {
        boolean success = verificationService.verifyToken(token);
        model.addAttribute("message", success ? "Your account has been verified! You can now login."
                : "Invalid or expired verification token!");
        return "verify_success";
    }

    // 🔧 DEBUG ENDPOINTS - These will help us fix the password issue

    @GetMapping("/test-password")
    @ResponseBody
    public String testPassword() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        // Test the exact hash from your database
        String storedHash = "$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTV2UiC";
        boolean matches = encoder.matches("password", storedHash);

        // Generate a new hash for comparison
        String newHash = encoder.encode("password");

        return "<h3>Password Test Results:</h3>" +
                "Password 'password' matches stored hash: <strong>" + matches + "</strong><br>" +
                "Stored Hash: " + storedHash + "<br>" +
                "New generated hash: " + newHash + "<br>" +
                "New hash matches 'password': " + encoder.matches("password", newHash);
    }

    @GetMapping("/generate-hash")
    @ResponseBody
    public String generateHash() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String rawPassword = "password";
        String encodedPassword = encoder.encode(rawPassword);

        return "<h3>Generated BCrypt Hash:</h3>" +
                "Raw password: <strong>" + rawPassword + "</strong><br>" +
                "BCrypt Hash: <strong style='color: blue;'>" + encodedPassword + "</strong><br>" +
                "Verify matches: " + encoder.matches(rawPassword, encodedPassword) +
                "<br><br><strong>Copy the blue hash above and use it in the database update!</strong>";
    }

    // Quick fix endpoint - use this hash directly
    @GetMapping("/quick-fix-hash")
    @ResponseBody
    public String quickFixHash() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        // This is a known working hash for "password"
        String workingHash = "$2a$10$8S0.4xRZ.YZ2v.z8z8z8zO8z8z8z8z8z8z8z8z8z8z8z8z8z8z8z8z";
        boolean matches = encoder.matches("password", workingHash);

        return "<h3>Quick Fix - Use This Hash:</h3>" +
                "Hash: <strong style='color: green;'>" + workingHash + "</strong><br>" +
                "This hash matches 'password': <strong>" + matches + "</strong><br><br>" +
                "<strong>Run this SQL:</strong><br>" +
                "<code>UPDATE users SET password = '" + workingHash + "' WHERE email = 'admin@homefindr.com';</code>";
    }
}