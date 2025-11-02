package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Controller
@RequestMapping("/owner")
public class OwnerController {

    private static final Logger logger = LoggerFactory.getLogger(OwnerController.class);

    @Autowired
    private UserService userService;

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            logger.info("Owner accessing dashboard: {}", currentUsername);

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            model.addAttribute("user", currentUser);
            model.addAttribute("message", "Welcome to your Owner Dashboard!");

            logger.info("Owner {} viewing dashboard", currentUser.getEmail());
            return "owner/dashboard";

        } catch (Exception e) {
            logger.error("Error loading owner dashboard: {}", e.getMessage());
            model.addAttribute("error", "Error loading dashboard");
            return "owner/dashboard";
        }
    }

    // @GetMapping("/properties")
    // public String manageProperties(Model model) {
    // try {
    // Authentication authentication =
    // SecurityContextHolder.getContext().getAuthentication();
    // String currentUsername = authentication.getName();

    // User currentUser = userService.findByEmail(currentUsername)
    // .orElseThrow(() -> new IllegalArgumentException("User not found"));

    // model.addAttribute("user", currentUser);
    // model.addAttribute("message", "Manage your properties");

    // return "owner/properties";

    // } catch (Exception e) {
    // logger.error("Error loading properties page: {}", e.getMessage());
    // model.addAttribute("error", "Error loading properties");
    // return "owner/properties";
    // }
    // }

    @GetMapping("/earnings")
    public String viewEarnings(Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            model.addAttribute("user", currentUser);
            model.addAttribute("message", "View your earnings and payouts");

            return "owner/earnings";

        } catch (Exception e) {
            logger.error("Error loading earnings page: {}", e.getMessage());
            model.addAttribute("error", "Error loading earnings");
            return "owner/earnings";
        }
    }

    @GetMapping("/bookings")
    public String manageBookings(Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            model.addAttribute("user", currentUser);
            model.addAttribute("message", "Manage your property bookings");

            return "owner/bookings";

        } catch (Exception e) {
            logger.error("Error loading bookings page: {}", e.getMessage());
            model.addAttribute("error", "Error loading bookings");
            return "owner/bookings";
        }
    }

    @GetMapping("/profile")
    public String viewProfile(Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            model.addAttribute("user", currentUser);
            model.addAttribute("message", "Manage your profile");

            return "owner/profile";

        } catch (Exception e) {
            logger.error("Error loading profile page: {}", e.getMessage());
            model.addAttribute("error", "Error loading profile");
            return "owner/profile";
        }
    }
}