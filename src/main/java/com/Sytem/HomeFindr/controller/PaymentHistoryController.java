package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Transaction;
import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.TransactionService;
import com.Sytem.HomeFindr.service.BookingService;
import com.Sytem.HomeFindr.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
@RequestMapping("/admin/payments")
@PreAuthorize("hasRole('ADMIN')")
public class PaymentHistoryController {

    private static final Logger logger = LoggerFactory.getLogger(PaymentHistoryController.class);

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private UserService userService;

    // ✅ Payment History Dashboard
    @GetMapping
    public String paymentHistoryDashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String paymentMethod,
            @RequestParam(required = false) String status,
            Model model) {

        try {
            LocalDateTime start = (startDate != null) ? startDate.atStartOfDay() : LocalDateTime.now().minusDays(30);
            LocalDateTime end = (endDate != null) ? endDate.atTime(LocalTime.MAX) : LocalDateTime.now();

            List<Transaction> transactions = transactionService.getTransactionsByFilters(start, end, paymentMethod,
                    status);
            Map<String, Object> stats = transactionService.getPaymentStatistics(start, end);

            model.addAttribute("transactions", transactions);
            model.addAttribute("stats", stats);
            model.addAttribute("startDate", startDate);
            model.addAttribute("endDate", endDate);
            model.addAttribute("paymentMethod", paymentMethod);
            model.addAttribute("status", status);
            model.addAttribute("today", LocalDate.now());
            model.addAttribute("paymentMethods", Transaction.TransactionType.values());
            model.addAttribute("statuses", Transaction.TransactionStatus.values());

            logger.info("💰 Loaded payment history - {} transactions, filters: {} to {}, method: {}, status: {}",
                    transactions.size(), startDate, endDate, paymentMethod, status);
            return "admin/payment-history";
        } catch (Exception e) {
            logger.error("❌ Error loading payment history: {}", e.getMessage());
            model.addAttribute("error", "Unable to load payment history");
            return "error";
        }
    }

    // ✅ View Transaction Details
    @GetMapping("/transaction/{id}")
    public String viewTransactionDetails(@PathVariable Long id, Model model) {
        try {
            Optional<Transaction> transactionOpt = transactionService.getTransactionById(id);
            if (transactionOpt.isEmpty()) {
                model.addAttribute("error", "Transaction not found");
                return "redirect:/admin/payments";
            }

            Transaction transaction = transactionOpt.get();
            model.addAttribute("transaction", transaction);

            // Get related booking info if available
            if (transaction.getBooking() != null) {
                Optional<Booking> bookingOpt = bookingService.getBookingById(transaction.getBooking().getId());
                bookingOpt.ifPresent(booking -> model.addAttribute("booking", booking));
            }

            // Get user info
            if (transaction.getWallet() != null && transaction.getWallet().getUser() != null) {
                model.addAttribute("user", transaction.getWallet().getUser());
            }

            logger.info("🔍 Viewed transaction details: {}", id);
            return "admin/transaction-details";
        } catch (Exception e) {
            logger.error("❌ Error loading transaction details {}: {}", id, e.getMessage());
            model.addAttribute("error", "Unable to load transaction details");
            return "error";
        }
    }

    // ✅ Export Payments to CSV
    @GetMapping("/export")
    public String exportPaymentsToCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Model model) {
        try {
            LocalDateTime start = (startDate != null) ? startDate.atStartOfDay() : LocalDateTime.now().minusDays(30);
            LocalDateTime end = (endDate != null) ? endDate.atTime(LocalTime.MAX) : LocalDateTime.now();

            String csvContent = transactionService.exportTransactionsToCsv(start, end);
            model.addAttribute("csvContent", csvContent);
            model.addAttribute("filename", "payment_history_" + LocalDate.now() + ".csv");

            logger.info("📊 Exported payment history to CSV: {} records", csvContent.split("\n").length - 1);
            return "admin/payment-export";
        } catch (Exception e) {
            logger.error("❌ Error exporting payments: {}", e.getMessage());
            model.addAttribute("error", "Failed to export payments");
            return "redirect:/admin/payments";
        }
    }

    // ✅ API: Get Payment Statistics
    @GetMapping("/api/statistics")
    @ResponseBody
    public Map<String, Object> getPaymentStatisticsApi(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        Map<String, Object> response = new HashMap<>();
        try {
            LocalDateTime start = (startDate != null) ? startDate.atStartOfDay() : LocalDateTime.now().minusDays(30);
            LocalDateTime end = (endDate != null) ? endDate.atTime(LocalTime.MAX) : LocalDateTime.now();

            Map<String, Object> stats = transactionService.getPaymentStatistics(start, end);
            response.put("success", true);
            response.put("statistics", stats);
            response.put("period", startDate + " to " + endDate);
        } catch (Exception e) {
            response.put("success", false);
            response.put("error", e.getMessage());
            logger.error("❌ API Error getting payment statistics: {}", e.getMessage());
        }
        return response;
    }

    // ✅ Search Payments by User
    @GetMapping("/search/user")
    public String searchPaymentsByUser(@RequestParam String email, Model model) {
        try {
            Optional<User> userOpt = userService.findByEmail(email);
            if (userOpt.isEmpty()) {
                model.addAttribute("error", "User not found with email: " + email);
                return "admin/payment-history";
            }

            User user = userOpt.get();
            List<Transaction> transactions = transactionService.getTransactionsByUserId(user.getId());
            Map<String, Object> stats = transactionService.getUserPaymentStatistics(user.getId());

            model.addAttribute("transactions", transactions);
            model.addAttribute("stats", stats);
            model.addAttribute("searchedUser", user);
            model.addAttribute("today", LocalDate.now());

            logger.info("👤 Loaded payment history for user: {} - {} transactions", email, transactions.size());
            return "admin/payment-history";
        } catch (Exception e) {
            logger.error("❌ Error searching payments for user {}: {}", email, e.getMessage());
            model.addAttribute("error", "Unable to search payments");
            return "admin/payment-history";
        }
    }

    // ✅ Update Transaction Status
    @PostMapping("/transaction/{id}/status")
    public String updateTransactionStatus(@PathVariable Long id,
            @RequestParam Transaction.TransactionStatus newStatus,
            RedirectAttributes redirectAttributes) {
        try {
            Transaction updatedTransaction = transactionService.updateTransactionStatus(id, newStatus);
            redirectAttributes.addFlashAttribute("success",
                    "Transaction status updated to: " + newStatus);
            logger.info("✅ Updated transaction {} status to {}", id, newStatus);
        } catch (Exception e) {
            logger.error("❌ Error updating transaction status {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to update transaction status");
        }
        return "redirect:/admin/payments/transaction/" + id;
    }

    // ✅ Refund Transaction
    @PostMapping("/transaction/{id}/refund")
    public String refundTransaction(@PathVariable Long id,
            @RequestParam(required = false) String refundReason,
            RedirectAttributes redirectAttributes) {
        try {
            Transaction refundedTransaction = transactionService.processRefund(id, refundReason);
            redirectAttributes.addFlashAttribute("success",
                    "Refund processed successfully for amount: ₱" + refundedTransaction.getAmount());
            logger.info("✅ Processed refund for transaction {}: ₱{}", id, refundedTransaction.getAmount());
        } catch (Exception e) {
            logger.error("❌ Error processing refund for transaction {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to process refund: " + e.getMessage());
        }
        return "redirect:/admin/payments/transaction/" + id;
    }
}