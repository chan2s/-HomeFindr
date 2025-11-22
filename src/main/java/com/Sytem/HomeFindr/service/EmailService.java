package com.Sytem.HomeFindr.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    @Autowired
    private JavaMailSender mailSender;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    public void sendVerificationEmail(String to, String token) {
        String subject = "Verify your HomeFindr account";
        String verificationUrl = baseUrl + "/verify?token=" + token;

        String message = "Welcome to HomeFindr!\n\n"
                + "Click the link below to verify your account:\n"
                + verificationUrl + "\n\n"
                + "If you didn't register, please ignore this email.";

        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setTo(to);
        mail.setSubject(subject);
        mail.setText(message);

        mailSender.send(mail);
    }

    /**
    
     */
    public void sendApprovalEmail(String to, String ownerName) {
        String subject = "🎉 Congratulations! Your HomeFindr Owner Account is Approved";

        String message = "Dear " + ownerName + ",\n\n"
                + "Great news! Your HomeFindr owner account has been approved! 🏠\n\n"
                + "You can now:\n"
                + "• List your properties (hotels, resorts, boarding houses)\n"
                + "• Start receiving bookings from guests\n"
                + "• Earn money with our platform\n"
                + "• Manage your properties through your owner dashboard\n\n"
                + "🔗 Access your owner dashboard here: " + baseUrl + "/owner/dashboard\n\n";

        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setTo(to);
        mail.setSubject(subject);
        mail.setText(message);

        mailSender.send(mail);
    }

    /**
     * Send rejection notification
     */
    public void sendRejectionEmail(String to, String ownerName, String reason) {
        String subject = "Update on Your HomeFindr Owner Application";

        String message = "Dear " + ownerName + ",\n\n"
                + "Thank you for your interest in becoming a HomeFindr property owner.\n\n"
                + "After reviewing your application, we're unable to approve your owner account ";

        if (reason != null && !reason.isEmpty()) {
            message += "for the following reason:\n" + reason + "\n\n";
        } else {
            message += "at this time.\n\n";
        }

        message += "You still have access to your account as a guest user. "
                + "You can continue using HomeFindr to book accommodations "
                + "or reapply as an owner in the future.\n\n"
                + "If you have any questions, please contact our support team.\n\n"
                + "Best regards,\n"
                + "The HomeFindr Team";

        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setTo(to);
        mail.setSubject(subject);
        mail.setText(message);

        mailSender.send(mail);
    }

    /**
     * NEW: Send property deactivation notification to owner
     */
    public void sendPropertyDeactivationEmail(String to, String ownerName, String propertyTitle,
            String propertyType, String reason, String city, String location) {
        String subject = "🚫 Important: Your Property Has Been Deactivated - HomeFindr";

        String message = "Dear " + ownerName + ",\n\n"
                + "We are writing to inform you that your property listing has been deactivated by our admin team.\n\n"
                + "Property Details:\n"
                + "• Property: " + propertyTitle + "\n"
                + "• Type: " + propertyType + "\n"
                + "• Location: " + city + ", " + location + "\n\n";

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

        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setTo(to);
        mail.setSubject(subject);
        mail.setText(message);

        mailSender.send(mail);
    }
}