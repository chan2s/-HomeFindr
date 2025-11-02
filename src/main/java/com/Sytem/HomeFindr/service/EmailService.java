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
     * Send approval notification to new owners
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
}