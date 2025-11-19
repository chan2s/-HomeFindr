package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.BookingService;
import com.Sytem.HomeFindr.service.MessageService;
import com.Sytem.HomeFindr.service.PropertyService;
import com.Sytem.HomeFindr.service.UserService;
import com.Sytem.HomeFindr.service.WalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/owner")
public class OwnerController {

    private static final Logger logger = LoggerFactory.getLogger(OwnerController.class);

    @Autowired
    private UserService userService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private WalletService walletService;

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            logger.info("Owner accessing dashboard: {}", currentUsername);

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            // Get unread message count for notification badge
            long unreadCount = messageService.getUnreadMessageCount(currentUser.getId());

            // Get owner's properties
            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());

            // Get booking statistics
            int totalBookings = 0;
            int pendingBookings = 0;
            int checkedInGuests = 0;
            BigDecimal totalEarnings = BigDecimal.ZERO;
            BigDecimal totalCommission = BigDecimal.ZERO;

            // ✅ FIXED: Use proper stream collection to avoid flatMap issues
            List<Booking> allPropertyBookings = new ArrayList<>();
            for (Property property : ownerProperties) {
                List<Booking> propertyBookings = bookingService.getBookingsByPropertyId(property.getId());
                allPropertyBookings.addAll(propertyBookings);
                totalBookings += propertyBookings.size();

                pendingBookings += propertyBookings.stream()
                        .filter(b -> b.getStatus() == Booking.BookingStatus.PENDING)
                        .count();

                checkedInGuests += propertyBookings.stream()
                        .filter(Booking::isCheckedIn)
                        .count();

                BigDecimal propertyEarnings = propertyBookings.stream()
                        .filter(b -> b.getStatus() == Booking.BookingStatus.CONFIRMED ||
                                b.getStatus() == Booking.BookingStatus.COMPLETED)
                        .map(Booking::getOwnerEarnings)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                totalEarnings = totalEarnings.add(propertyEarnings);

                BigDecimal propertyCommission = propertyBookings.stream()
                        .filter(b -> b.getStatus() == Booking.BookingStatus.CONFIRMED ||
                                b.getStatus() == Booking.BookingStatus.COMPLETED)
                        .map(Booking::getCommissionAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                totalCommission = totalCommission.add(propertyCommission);
            }

            // Get wallet balance
            BigDecimal walletBalance = walletService.getWalletBalance(currentUser.getId());

            model.addAttribute("user", currentUser);
            model.addAttribute("unreadCount", unreadCount);
            model.addAttribute("totalProperties", ownerProperties.size());
            model.addAttribute("totalBookings", totalBookings);
            model.addAttribute("pendingBookings", pendingBookings);
            model.addAttribute("checkedInGuests", checkedInGuests);
            model.addAttribute("totalEarnings", totalEarnings);
            model.addAttribute("totalCommission", totalCommission);
            model.addAttribute("walletBalance", walletBalance);
            model.addAttribute("message", "Welcome to your Owner Dashboard!");

            logger.info("Owner {} viewing dashboard", currentUser.getEmail());
            return "owner/dashboard";

        } catch (Exception e) {
            logger.error("Error loading owner dashboard: {}", e.getMessage());
            model.addAttribute("error", "Error loading dashboard");
            return "owner/dashboard";
        }
    }

    @GetMapping("/earnings")
    public String viewEarnings(Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            // Get owner's properties and calculate earnings
            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());
            BigDecimal totalEarnings = BigDecimal.ZERO;
            BigDecimal totalCommission = BigDecimal.ZERO;
            int completedBookings = 0;

            for (Property property : ownerProperties) {
                List<Booking> propertyBookings = bookingService.getBookingsByPropertyId(property.getId());
                BigDecimal propertyEarnings = propertyBookings.stream()
                        .filter(b -> b.getStatus() == Booking.BookingStatus.CONFIRMED ||
                                b.getStatus() == Booking.BookingStatus.COMPLETED)
                        .map(Booking::getOwnerEarnings)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                totalEarnings = totalEarnings.add(propertyEarnings);

                BigDecimal propertyCommission = propertyBookings.stream()
                        .filter(b -> b.getStatus() == Booking.BookingStatus.CONFIRMED ||
                                b.getStatus() == Booking.BookingStatus.COMPLETED)
                        .map(Booking::getCommissionAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                totalCommission = totalCommission.add(propertyCommission);

                completedBookings += propertyBookings.stream()
                        .filter(b -> b.getStatus() == Booking.BookingStatus.COMPLETED)
                        .count();
            }

            // Get wallet balance and transaction history
            BigDecimal walletBalance = walletService.getWalletBalance(currentUser.getId());
            List<com.Sytem.HomeFindr.entity.Transaction> transactions = walletService
                    .getTransactionHistory(currentUser.getId());

            model.addAttribute("user", currentUser);
            model.addAttribute("totalEarnings", totalEarnings);
            model.addAttribute("totalCommission", totalCommission);
            model.addAttribute("completedBookings", completedBookings);
            model.addAttribute("totalProperties", ownerProperties.size());
            model.addAttribute("walletBalance", walletBalance);
            model.addAttribute("transactions", transactions);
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

            // Get all bookings for owner's properties
            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());

            // ✅ FIXED: Use proper collection to avoid stream issues
            List<Booking> allBookings = new ArrayList<>();
            for (Property property : ownerProperties) {
                List<Booking> propertyBookings = bookingService.getBookingsByPropertyId(property.getId());
                allBookings.addAll(propertyBookings);
            }

            // Sort by creation date (newest first)
            allBookings.sort((b1, b2) -> b2.getCreatedAt().compareTo(b1.getCreatedAt()));

            // Get booking counts by status
            long pendingCount = allBookings.stream()
                    .filter(b -> b.getStatus() == Booking.BookingStatus.PENDING)
                    .count();
            long confirmedCount = allBookings.stream()
                    .filter(b -> b.getStatus() == Booking.BookingStatus.CONFIRMED)
                    .count();
            long cancelledCount = allBookings.stream()
                    .filter(b -> b.getStatus() == Booking.BookingStatus.CANCELLED)
                    .count();
            long completedCount = allBookings.stream()
                    .filter(b -> b.getStatus() == Booking.BookingStatus.COMPLETED)
                    .count();
            long reservedCount = allBookings.stream()
                    .filter(b -> b.getStatus() == Booking.BookingStatus.RESERVED)
                    .count();
            long checkedInCount = allBookings.stream()
                    .filter(Booking::isCheckedIn)
                    .count();

            model.addAttribute("user", currentUser);
            model.addAttribute("bookings", allBookings);
            model.addAttribute("pendingCount", pendingCount);
            model.addAttribute("confirmedCount", confirmedCount);
            model.addAttribute("cancelledCount", cancelledCount);
            model.addAttribute("completedCount", completedCount);
            model.addAttribute("reservedCount", reservedCount);
            model.addAttribute("checkedInCount", checkedInCount);
            model.addAttribute("message", "Manage your property bookings");

            return "owner/bookings";

        } catch (Exception e) {
            logger.error("Error loading bookings page: {}", e.getMessage());
            model.addAttribute("error", "Error loading bookings");
            return "owner/bookings";
        }
    }

    // ✅ NEW: Check-in guest endpoint
    @PostMapping("/bookings/{id}/checkin")
    public String checkInGuest(@PathVariable Long id, Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            // Verify the booking belongs to owner's property
            Booking booking = bookingService.getBookingById(id)
                    .orElseThrow(() -> new RuntimeException("Booking not found"));

            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());
            boolean isOwnerProperty = ownerProperties.stream()
                    .anyMatch(property -> property.getId().equals(booking.getProperty().getId()));

            if (!isOwnerProperty) {
                throw new RuntimeException("Unauthorized to manage this booking");
            }

            // Check if guest can check in
            if (!booking.canCheckIn()) {
                model.addAttribute("error", "Guest cannot check in at this time");
                return "redirect:/owner/bookings";
            }

            bookingService.checkInGuest(id);
            model.addAttribute("success", "Guest checked in successfully!");

            logger.info("✅ Owner {} checked in guest for booking {}", currentUser.getEmail(), id);

        } catch (Exception e) {
            logger.error("Error checking in guest: {}", e.getMessage());
            model.addAttribute("error", "Error checking in guest: " + e.getMessage());
        }

        return "redirect:/owner/bookings";
    }

    @PostMapping("/bookings/{id}/confirm")
    public String confirmBooking(@PathVariable Long id, Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            // Verify the booking belongs to owner's property
            Booking booking = bookingService.getBookingById(id)
                    .orElseThrow(() -> new RuntimeException("Booking not found"));

            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());
            boolean isOwnerProperty = ownerProperties.stream()
                    .anyMatch(property -> property.getId().equals(booking.getProperty().getId()));

            if (!isOwnerProperty) {
                throw new RuntimeException("Unauthorized to manage this booking");
            }

            bookingService.confirmBooking(id);
            model.addAttribute("success", "Booking confirmed successfully!");

        } catch (Exception e) {
            logger.error("Error confirming booking: {}", e.getMessage());
            model.addAttribute("error", "Error confirming booking: " + e.getMessage());
        }

        return "redirect:/owner/bookings";
    }

    @PostMapping("/bookings/{id}/cancel")
    public String cancelBooking(@PathVariable Long id,
            @RequestParam(required = false) String cancellationReason,
            Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            // Verify the booking belongs to owner's property
            Booking booking = bookingService.getBookingById(id)
                    .orElseThrow(() -> new RuntimeException("Booking not found"));

            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());
            boolean isOwnerProperty = ownerProperties.stream()
                    .anyMatch(property -> property.getId().equals(booking.getProperty().getId()));

            if (!isOwnerProperty) {
                throw new RuntimeException("Unauthorized to manage this booking");
            }

            bookingService.cancelBooking(id, cancellationReason != null ? cancellationReason : "Cancelled by owner");
            model.addAttribute("success", "Booking cancelled successfully!");

        } catch (Exception e) {
            logger.error("Error cancelling booking: {}", e.getMessage());
            model.addAttribute("error", "Error cancelling booking: " + e.getMessage());
        }

        return "redirect:/owner/bookings";
    }

    @PostMapping("/bookings/{id}/complete")
    public String completeBooking(@PathVariable Long id, Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            // Verify the booking belongs to owner's property
            Booking booking = bookingService.getBookingById(id)
                    .orElseThrow(() -> new RuntimeException("Booking not found"));

            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());
            boolean isOwnerProperty = ownerProperties.stream()
                    .anyMatch(property -> property.getId().equals(booking.getProperty().getId()));

            if (!isOwnerProperty) {
                throw new RuntimeException("Unauthorized to manage this booking");
            }

            bookingService.completeBooking(id);
            model.addAttribute("success", "Booking marked as completed!");

        } catch (Exception e) {
            logger.error("Error completing booking: {}", e.getMessage());
            model.addAttribute("error", "Error completing booking: " + e.getMessage());
        }

        return "redirect:/owner/bookings";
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

    // ✅ NEW: Withdraw earnings to bank
    @PostMapping("/withdraw")
    public String withdrawEarnings(@RequestParam BigDecimal amount,
            @RequestParam String bankAccount,
            Model model) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                model.addAttribute("error", "Withdrawal amount must be positive");
                return "redirect:/owner/earnings";
            }

            // Process withdrawal
            walletService.withdrawFromWallet(currentUser.getId(), amount,
                    "Withdrawal to bank account: " + bankAccount);

            model.addAttribute("success", "Successfully withdrew ₱" + amount + " to your bank account");

        } catch (Exception e) {
            logger.error("Error processing withdrawal: {}", e.getMessage());
            model.addAttribute("error", "Failed to process withdrawal: " + e.getMessage());
        }

        return "redirect:/owner/earnings";
    }

    // Helper method to get current user
    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String currentUsername = authentication.getName();
        return userService.findByEmail(currentUsername)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }
}