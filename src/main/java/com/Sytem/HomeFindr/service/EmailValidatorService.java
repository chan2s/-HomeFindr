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
                logger.info("Domain {} has valid MX records", domain);
                return true;
            }
        } catch (NamingException e) {
            logger.warn("No MX records found for domain: {}", domain);
        }

        return false;
    }

    /**
     * Comprehensive email validation
     */
    public ValidationResult validateEmail(String email) {
        ValidationResult result = new ValidationResult();
        result.setEmail(email);

        // Check format
        if (!isValidFormat(email)) {
            result.setValid(false);
            result.addError("Invalid email format");
            return result;
        }

        // Check for test domains
        if (isTestEmail(email)) {
            result.setValid(false);
            result.addError("Test/example email addresses are not allowed");
            return result;
        }

        // Check for disposable emails
        if (isDisposableEmail(email)) {
            result.setValid(false);
            result.addError("Disposable/temporary email addresses are not allowed");
            return result;
        }

        // Check MX records (optional - can be slow)
        // Uncomment if you want to verify domain has mail servers
        /*
         * if (!hasValidMXRecord(email)) {
         * result.setValid(false);
         * result.addError("Email domain does not have valid mail servers");
         * return result;
         * }
         */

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

        public String getErrorMessage() {
            return String.join(", ", errors);
        }
    }
}