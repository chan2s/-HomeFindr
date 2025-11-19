package com.Sytem.HomeFindr.service;

import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class EmailValidatorService {

    private static final Logger logger = LoggerFactory.getLogger(EmailValidatorService.class);

    // RFC 5322 compliant email regex
    private static final String EMAIL_REGEX = "^[a-zA-Z0-9_+&*-]+(?:\\.[a-zA-Z0-9_+&*-]+)*@(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,7}$";
    private static final Pattern EMAIL_PATTERN = Pattern.compile(EMAIL_REGEX);

    // Known disposable/temporary email domains
    private static final List<String> DISPOSABLE_DOMAINS = List.of(
            "mailinator.com", "guerrillamail.com", "10minutemail.com",
            "tempmail.com", "throwaway.email", "temp-mail.org",
            "yopmail.com", "fakeinbox.com", "trashmail.com");

    // Test/example domains
    private static final List<String> TEST_DOMAINS = List.of(
            "test.com", "example.com", "example.org", "example.net",
            "temp.com", "fake.com", "invalid.com");

    /**
     * Validates email format using regex
     */
    public boolean isValidFormat(String email) {
        if (email == null || email.trim().isEmpty()) {
            return false;
        }
        return EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    /**
     * Checks if email domain is a disposable/temporary email service
     */
    public boolean isDisposableEmail(String email) {
        if (email == null || !email.contains("@")) {
            return false;
        }

        String domain = email.substring(email.indexOf('@') + 1).toLowerCase();
        return DISPOSABLE_DOMAINS.contains(domain);
    }

    /**
     * Checks if email domain is a test/example domain
     */
    public boolean isTestEmail(String email) {
        if (email == null || !email.contains("@")) {
            return false;
        }

        String domain = email.substring(email.indexOf('@') + 1).toLowerCase();
        return TEST_DOMAINS.contains(domain);
    }

    /**
     * Checks if domain has valid MX records (mail server)
     */
    public boolean hasValidMXRecord(String email) {
        if (email == null || !email.contains("@")) {
            return false;
        }

        String domain = email.substring(email.indexOf('@') + 1);

        try {
            Hashtable<String, String> env = new Hashtable<>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            DirContext ctx = new InitialDirContext(env);

            Attributes attrs = ctx.getAttributes(domain, new String[] { "MX" });
            Attribute attr = attrs.get("MX");

            if (attr != null && attr.size() > 0) {
                logger.info("✅ Domain {} has valid MX records", domain);
                return true;
            }
        } catch (NamingException e) {
            logger.warn("⚠️ No MX records found for domain: {} - {}", domain, e.getMessage());
        }

        return false;
    }

    /**
     * Comprehensive email validation with detailed logging
     */
    public ValidationResult validateEmail(String email) {
        ValidationResult result = new ValidationResult();
        result.setEmail(email);

        logger.info("🔍 Starting validation for email: {}", email);

        // Check format
        if (!isValidFormat(email)) {
            logger.error("❌ VALIDATION FAILED: Invalid email format for: {}", email);
            result.setValid(false);
            result.addError("Invalid email format. Please enter a valid email address.");
            return result;
        }
        logger.info("✅ Email format is valid");

        // Check for test domains
        if (isTestEmail(email)) {
            logger.error("❌ VALIDATION FAILED: Test/example domain detected: {}", email);
            result.setValid(false);
            result.addError("Test/example email addresses (like test.com, example.com) are not allowed.");
            return result;
        }
        logger.info("✅ Not a test/example domain");

        // Check for disposable emails - WARNING ONLY, NOT BLOCKING
        if (isDisposableEmail(email)) {
            logger.warn("⚠️ WARNING: Disposable email detected: {} (Allowing registration but logging warning)", email);
            result.addWarning("Note: Disposable email addresses may have limited functionality.");
            // NOT blocking - just logging
        } else {
            logger.info("✅ Not a disposable email");
        }

        // MX Record check - OPTIONAL and NON-BLOCKING
        // Only log warnings if MX records are missing, but don't block registration
        try {
            if (!hasValidMXRecord(email)) {
                logger.warn("⚠️ WARNING: No MX records found for domain, but allowing registration: {}", email);
                result.addWarning(
                        "Email domain verification could not be completed. Please ensure your email is correct.");
            } else {
                logger.info("✅ MX records verified");
            }
        } catch (Exception e) {
            logger.warn("⚠️ WARNING: MX check failed for {}, but allowing registration: {}", email, e.getMessage());
        }

        logger.info("✅ EMAIL VALIDATION PASSED: {}", email);
        result.setValid(true);
        return result;
    }

    /**
     * Result class for validation
     */
    public static class ValidationResult {
        private String email;
        private boolean valid;
        private List<String> errors = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public boolean isValid() {
            return valid;
        }

        public void setValid(boolean valid) {
            this.valid = valid;
        }

        public List<String> getErrors() {
            return errors;
        }

        public void addError(String error) {
            this.errors.add(error);
        }

        public List<String> getWarnings() {
            return warnings;
        }

        public void addWarning(String warning) {
            this.warnings.add(warning);
        }

        public String getErrorMessage() {
            return String.join(", ", errors);
        }

        public String getWarningMessage() {
            return String.join(", ", warnings);
        }

        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }
    }
}