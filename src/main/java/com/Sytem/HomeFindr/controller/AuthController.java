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

import java.util.List;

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
    private OwnerAgreementRepository ownerAgreementRepository;

    // Simple email validation
    private boolean isValidEmailFormat(String email) {
        if (email == null)
            return false;
        String emailRegex = "^[a-zA-Z0-9_+&*-]+(?:\\.[a-zA-Z0-9_+&*-]+)*@(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,7}$";
        return email.matches(emailRegex);
    }

    private boolean isDisposableDomain(String email) {
        if (email == null || !email.contains("@"))
            return false;
        String domain = email.substring(email.indexOf('@') + 1).toLowerCase();
        List<String> disposableDomains = List.of(
                "mailinator.com", "guerrillamail.com", "10minutemail.com",
                "tempmail.com", "throwaway.email", "temp-mail.org",
                "yopmail.com", "fakeinbox.com", "trashmail.com");
        return disposableDomains.contains(domain);
    }

    private boolean isTestDomain(String email) {
        if (email == null || !email.contains("@"))
            return false;
        String domain = email.substring(email.indexOf('@') + 1).toLowerCase();
        List<String> testDomains = List.of(
                "test.com", "example.com", "example.org", "example.net",
                "temp.com", "fake.com", "invalid.com");
        return testDomains.contains(domain);
    }

    @GetMapping("/login")
    public String showLoginPage() {
        return "login";
    }

    @GetMapping("/register")
    public String showRegisterPage(Model model) {
        model.addAttribute("user", new User());
        return "register";
    }

    // 👉 Handle registration form submit - WITH STRICT VALIDATION
    @PostMapping("/register")
    public String registerUser(
            @RequestParam("fullName") String fullName,
            @RequestParam("email") String email,
            @RequestParam("password") String password,
            @RequestParam(value = "licenseImage", required = false) MultipartFile licenseImage,
            @RequestParam(value = "acceptAgreement", defaultValue = "false") Boolean acceptAgreement,
            Model model) {

        logger.info("=== Registration attempt ===");
        logger.info("Email: {}", email);
        logger.info("Full Name: {}", fullName);

        try {
            // ✅ Validate full name
            if (fullName == null || fullName.trim().isEmpty()) {
                model.addAttribute("error", "Full name is required!");
                logger.warn("Registration failed: Empty full name");
                return "register";
            }

            String cleanEmail = email != null ? email.trim().toLowerCase() : "";

            // ✅ STRICT email validation
            if (!isValidEmailFormat(cleanEmail)) {
                model.addAttribute("error", "Invalid email format. Please enter a valid email address.");
                logger.warn("❌ REGISTRATION BLOCKED - Invalid email format: {}", cleanEmail);
                return "register";
            }

            // ✅ Check for disposable emails
            if (isDisposableDomain(cleanEmail)) {
                model.addAttribute("error",
                        "Disposable/temporary email addresses are not allowed. Please use a permanent email address.");
                logger.warn("❌ REGISTRATION BLOCKED - Disposable email: {}", cleanEmail);
                return "register";
            }

            // ✅ Check for test domains
            if (isTestDomain(cleanEmail)) {
                model.addAttribute("error",
                        "Test/example email addresses are not allowed. Please use a real email address.");
                logger.warn("❌ REGISTRATION BLOCKED - Test domain: {}", cleanEmail);
                return "register";
            }

            // ✅ Check if email already exists
            if (userService.emailExists(cleanEmail)) {
                model.addAttribute("error",
                        "An account with this email already exists. Please use a different email or login.");
                logger.warn("❌ REGISTRATION BLOCKED - Email already exists: {}", cleanEmail);
                return "register";
            }

            // ✅ Validate password strength
            if (password == null || password.length() < 6) {
                model.addAttribute("error", "Password must be at least 6 characters long!");
                logger.warn("Registration failed: Weak password");
                return "register";
            }

            // ✅ Check: If license uploaded but agreement not accepted
            boolean hasLicense = licenseImage != null && !licenseImage.isEmpty();
            if (hasLicense && !acceptAgreement) {
                logger.warn("License uploaded but agreement not accepted for: {}", cleanEmail);
                model.addAttribute("error", "You must accept the Owner Agreement to register as a property owner!");
                return "register";
            }

            // ✅ All validations passed - create user
            User user = new User();
            user.setFullName(fullName.trim());
            user.setEmail(cleanEmail);
            user.setPassword(password);

            User savedUser = userService.registerUser(user, licenseImage);
            logger.info("✅ User registered successfully with ID: {}", savedUser.getId());

            // ✅ Create owner agreement if applicable
            if (hasLicense && acceptAgreement) {
                OwnerAgreement agreement = new OwnerAgreement(savedUser);
                ownerAgreementRepository.save(agreement);
                logger.info("Owner agreement created for PENDING_OWNER: {}", savedUser.getEmail());
            }

            // ✅ Create verification token and send email
            var token = verificationService.createVerificationToken(savedUser);

            try {
                emailService.sendVerificationEmail(savedUser.getEmail(), token.getToken());
                logger.info("Verification email sent to: {}", savedUser.getEmail());

                String roleMessage = hasLicense && acceptAgreement ? "property owner (pending approval)" : "guest user";
                model.addAttribute("message", "Registration successful as " + roleMessage +
                        "! Please check your email to verify your account.");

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
            logger.error("=== REGISTRATION FAILED ===", e);
            model.addAttribute("error", "Registration failed: " + e.getMessage());
            return "register";
        }
    }

    @GetMapping("/verify")
    public String verifyEmail(@RequestParam("token") String token, Model model) {
        boolean success = verificationService.verifyToken(token);
        model.addAttribute("message", success ? "Your account has been verified! You can now login."
                : "Invalid or expired verification token!");
        return "verify_success";
    }

    // Debug endpoint to test validation
    @GetMapping("/test-validation")
    @ResponseBody
    public String testValidation() {
        StringBuilder result = new StringBuilder();
        result.append("<h3>Email Validation Test</h3>");

        String[] testEmails = {
                "test@gmail.com",
                "test@mailinator.com",
                "user@example.com",
                "invalid-email",
                "real@yahoo.com"
        };

        for (String email : testEmails) {
            result.append("<p><strong>").append(email).append("</strong><br>");
            result.append("Format: ").append(isValidEmailFormat(email)).append(" | ");
            result.append("Disposable: ").append(isDisposableDomain(email)).append(" | ");
            result.append("Test Domain: ").append(isTestDomain(email)).append(" | ");
            result.append("<strong>Overall: ").append(
                    isValidEmailFormat(email) && !isDisposableDomain(email) && !isTestDomain(email))
                    .append("</strong></p>");
        }

        return result.toString();
    }
}