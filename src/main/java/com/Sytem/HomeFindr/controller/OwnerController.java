package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.BookingService;
import com.Sytem.HomeFindr.service.MessageService;
import com.Sytem.HomeFindr.service.PropertyService;
import com.Sytem.HomeFindr.service.UserService;
import com.Sytem.HomeFindr.service.WalletService;
import com.Sytem.HomeFindr.service.AdminEarningsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    @Autowired
    private AdminEarningsService adminEarningsService;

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
            BigDecimal pendingPayouts = BigDecimal.ZERO;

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
                        .filter(b -> b.isCheckedIn() && !b.isCheckedOut())
                        .count();
                // ✅ FIXED: Only calculate commission (not earnings)
                BigDecimal propertyCommission = propertyBookings.stream()
                        .filter(b -> b.getStatus() == Booking.BookingStatus.CONFIRMED ||
                                b.getStatus() == Booking.BookingStatus.COMPLETED)
                        .map(Booking::getCommissionAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                totalCommission = totalCommission.add(propertyCommission);
            }

            // ✅ FIXED: Get BOTH totalEarnings AND pendingPayouts from AdminEarnings
            try {
                var ownerPayoutStats = adminEarningsService.getOwnerPayoutStatistics(currentUser.getId());
                totalEarnings = (BigDecimal) ownerPayoutStats.get("totalPayouts"); // ACTUAL paid out earnings
                pendingPayouts = (BigDecimal) ownerPayoutStats.get("pendingPayouts"); // Money waiting with admin
                logger.info("💰 Owner {} - Total Earnings (Paid): ₱{}, Pending Payouts: ₱{}",
                        currentUser.getEmail(), totalEarnings, pendingPayouts);
            } catch (Exception e) {
                logger.error("❌ Error calculating earnings data: {}", e.getMessage());
                totalEarnings = BigDecimal.ZERO;
                pendingPayouts = BigDecimal.ZERO;
            }

            // Get wallet balance
            BigDecimal walletBalance = walletService.getWalletBalance(currentUser.getId());

            model.addAttribute("user", currentUser);
            model.addAttribute("unreadCount", unreadCount);
            model.addAttribute("totalProperties", ownerProperties.size());
            model.addAttribute("totalBookings", totalBookings);
            model.addAttribute("pendingBookings", pendingBookings);
            model.addAttribute("checkedInGuests", checkedInGuests);
            model.addAttribute("totalEarnings", totalEarnings); // Now shows ACTUAL paid out earnings
            model.addAttribute("totalCommission", totalCommission);
            model.addAttribute("pendingPayouts", pendingPayouts); // Money waiting with admin
            model.addAttribute("walletBalance", walletBalance); // Money in wallet
            model.addAttribute("message", "Welcome to your Owner Dashboard!");

            logger.info("Owner {} viewing dashboard - Wallet: ₱{}, Total Earnings: ₱{}, Pending Payouts: ₱{}",
                    currentUser.getEmail(), walletBalance, totalEarnings, pendingPayouts);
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

            // Get owner's properties and calculate commission
            List<Property> ownerProperties = propertyService.getPropertiesByOwner(currentUser.getId());
            BigDecimal totalEarnings = BigDecimal.ZERO;
            BigDecimal totalCommission = BigDecimal.ZERO;
            BigDecimal pendingPayouts = BigDecimal.ZERO;
            int completedBookings = 0;

            for (Property property : ownerProperties) {
                List<Booking> propertyBookings = bookingService.getBookingsByPropertyId(property.getId());

                // ✅ FIXED: Only calculate commission (not earnings)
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

            // ✅ FIXED: Get BOTH totalEarnings AND pendingPayouts from AdminEarnings
            try {
                var ownerPayoutStats = adminEarningsService.getOwnerPayoutStatistics(currentUser.getId());
                totalEarnings = (BigDecimal) ownerPayoutStats.get("totalPayouts"); // ACTUAL paid out earnings
                pendingPayouts = (BigDecimal) ownerPayoutStats.get("pendingPayouts"); // Money waiting with admin
            } catch (Exception e) {
                logger.error("❌ Error calculating earnings data: {}", e.getMessage());
                totalEarnings = BigDecimal.ZERO;
                pendingPayouts = BigDecimal.ZERO;
            }

            // Get wallet balance and transaction history
            BigDecimal walletBalance = walletService.getWalletBalance(currentUser.getId());
            List<com.Sytem.HomeFindr.entity.Transaction> transactions = walletService
                    .getTransactionHistory(currentUser.getId());

            model.addAttribute("user", currentUser);
            model.addAttribute("totalEarnings", totalEarnings); // Now shows ACTUAL paid out earnings
            model.addAttribute("totalCommission", totalCommission);
            model.addAttribute("pendingPayouts", pendingPayouts); // Money waiting with admin
            model.addAttribute("completedBookings", completedBookings);
            model.addAttribute("totalProperties", ownerProperties.size());
            model.addAttribute("walletBalance", walletBalance); // Money in wallet
            model.addAttribute("transactions", transactions);
            model.addAttribute("message", "View your earnings and payouts");

            return "owner/earnings";

        } catch (Exception e) {
            logger.error("Error loading earnings page: {}", e.getMessage());
            model.addAttribute("error", "Error loading earnings");
            return "owner/earnings";
        }
    }

    // ✅ NEW: For earnings graphs feature
    @GetMapping("/earnings/data")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getEarningsData(
            @RequestParam(required = false) Long propertyId,
            @RequestParam(defaultValue = "month") String period) {

        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            logger.info("📊 API Request - /owner/earnings/data - propertyId={}, period={}", propertyId, period);

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            logger.info("✅ User authenticated: {} (ID: {})", currentUser.getEmail(), currentUser.getId());

            Map<String, Object> data = adminEarningsService.getPropertyEarningsData(
                    currentUser.getId(),
                    propertyId,
                    period);

            logger.info("✅ Returning earnings data: {}", data.keySet());
            return ResponseEntity.ok(data);

        } catch (Exception e) {
            logger.error("❌ Error getting earnings data: {}", e.getMessage(), e);
            Map<String, Object> error = new HashMap<>();
            error.put("error", "Failed to load earnings data: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
    }

    // ✅ NEW: For earnings graphs feature
    @GetMapping("/earnings/property-stats")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getPropertyEarningsStats() {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            logger.info("📊 API Request - /owner/earnings/property-stats");

            User currentUser = userService.findByEmail(currentUsername)
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));

            logger.info("✅ User authenticated: {} (ID: {})", currentUser.getEmail(), currentUser.getId());

            Map<String, Object> stats = adminEarningsService.getPropertyEarningsBreakdown(currentUser.getId());

            logger.info("✅ Returning property stats: {}", stats.keySet());
            return ResponseEntity.ok(stats);

        } catch (Exception e) {
            logger.error("❌ Error getting property earnings stats: {}", e.getMessage(), e);
            Map<String, Object> error = new HashMap<>();
            error.put("error", "Failed to load property statistics: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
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

    // ✅ FIXED: Check-out guest endpoint - supports both GET and POST
    @RequestMapping(value = "/bookings/{id}/checkout", method = { RequestMethod.GET, RequestMethod.POST })
    public String checkOutGuest(@PathVariable Long id,
            @RequestParam(required = false) String checkoutNotes,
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

            // Check if guest can check out
            if (!booking.canCheckOut()) {
                model.addAttribute("error", "Guest cannot check out at this time");
                return "redirect:/owner/bookings";
            }

            bookingService.checkOutGuest(id, checkoutNotes);
            model.addAttribute("success", "Guest checked out successfully!");

            logger.info("✅ Owner {} checked out guest for booking {}", currentUser.getEmail(), id);

        } catch (Exception e) {
            logger.error("Error checking out guest: {}", e.getMessage());
            model.addAttribute("error", "Error checking out guest: " + e.getMessage());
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