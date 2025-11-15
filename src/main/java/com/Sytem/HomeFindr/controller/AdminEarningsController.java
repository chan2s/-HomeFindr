package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.AdminEarnings;
import com.Sytem.HomeFindr.service.AdminEarningsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin/earnings")
@PreAuthorize("hasRole('ADMIN')")
public class AdminEarningsController {

    private static final Logger logger = LoggerFactory.getLogger(AdminEarningsController.class);

    @Autowired
    private AdminEarningsService adminEarningsService;

    // ✅ Admin Earnings Dashboard
    @GetMapping
    public String earningsDashboard(Model model) {
        try {
            Map<String, Object> stats = adminEarningsService.getDashboardStatistics();
            List<AdminEarnings> recentEarnings = adminEarningsService.getRecentEarnings(10);
            List<AdminEarnings> pendingPayouts = adminEarningsService.getPendingPayouts();

            model.addAttribute("stats", stats);
            model.addAttribute("recentEarnings", recentEarnings);
            model.addAttribute("pendingPayouts", pendingPayouts);
            model.addAttribute("today", LocalDate.now());

            logger.info("📊 Loaded admin earnings dashboard - {} pending payouts", pendingPayouts.size());
            return "admin/earnings-dashboard";
        } catch (Exception e) {
            logger.error("❌ Error loading earnings dashboard: {}", e.getMessage());
            model.addAttribute("error", "Unable to load earnings dashboard");
            return "error";
        }
    }

    // ✅ Earnings by Date Range
    @GetMapping("/by-date")
    public String earningsByDateRange(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Model model) {
        try {
            LocalDateTime start = (startDate != null) ? startDate.atStartOfDay() : LocalDateTime.now().minusDays(30);
            LocalDateTime end = (endDate != null) ? endDate.atTime(LocalTime.MAX) : LocalDateTime.now();

            List<AdminEarnings> earnings = adminEarningsService.getEarningsByDateRange(start, end);
            Map<String, Object> stats = adminEarningsService.getDashboardStatistics();

            model.addAttribute("earnings", earnings);
            model.addAttribute("stats", stats);
            model.addAttribute("startDate", startDate);
            model.addAttribute("endDate", endDate);
            model.addAttribute("today", LocalDate.now());

            logger.info("📈 Loaded earnings for date range: {} to {} - {} records", start, end, earnings.size());
            return "admin/earnings-by-date";
        } catch (Exception e) {
            logger.error("❌ Error loading earnings by date range: {}", e.getMessage());
            model.addAttribute("error", "Unable to load earnings data");
            return "error";
        }
    }

    // ✅ Pending Payouts Management
    @GetMapping("/payouts")
    public String pendingPayouts(Model model) {
        try {
            List<AdminEarnings> pendingPayouts = adminEarningsService.getPendingPayouts();
            Map<String, Object> stats = adminEarningsService.getDashboardStatistics();

            model.addAttribute("pendingPayouts", pendingPayouts);
            model.addAttribute("stats", stats);
            model.addAttribute("today", LocalDate.now());

            logger.info("💰 Loaded {} pending payouts", pendingPayouts.size());
            return "admin/pending-payouts";
        } catch (Exception e) {
            logger.error("❌ Error loading pending payouts: {}", e.getMessage());
            model.addAttribute("error", "Unable to load pending payouts");
            return "error";
        }
    }

    // ✅ Process Single Payout
    @PostMapping("/payouts/process/{earningsId}")
    public String processPayout(@PathVariable Long earningsId, Model model) {
        try {
            AdminEarnings processedEarnings = adminEarningsService.processPayout(earningsId);

            model.addAttribute("success",
                    "Successfully processed payout of ₱" + processedEarnings.getOwnerPayout() + " to owner");

            logger.info("✅ Processed payout for earnings ID: {}", earningsId);
            return "redirect:/admin/earnings/payouts";
        } catch (Exception e) {
            logger.error("❌ Error processing payout {}: {}", earningsId, e.getMessage());
            model.addAttribute("error", "Failed to process payout: " + e.getMessage());
            return "redirect:/admin/earnings/payouts";
        }
    }

    // ✅ NEW: Force process payout (bypass checks for debugging)
    @PostMapping("/payouts/force-process/{earningsId}")
    public String forceProcessPayout(@PathVariable Long earningsId, Model model) {
        try {
            AdminEarnings processedEarnings = adminEarningsService.forceProcessPayout(earningsId);

            model.addAttribute("success",
                    "FORCE SUCCESS: Processed payout of ₱" + processedEarnings.getOwnerPayout() + " to owner");

            logger.warn("⚠️ Force processed payout for earnings ID: {}", earningsId);
            return "redirect:/admin/earnings/payouts";
        } catch (Exception e) {
            logger.error("❌ Error force processing payout {}: {}", earningsId, e.getMessage());
            model.addAttribute("error", "Failed to force process payout: " + e.getMessage());
            return "redirect:/admin/earnings/payouts";
        }
    }

    // ✅ Process All Pending Payouts
    @PostMapping("/payouts/process-all")
    public String processAllPayouts(Model model) {
        try {
            int processedCount = adminEarningsService.processAllPendingPayouts();

            model.addAttribute("success",
                    "Successfully processed " + processedCount + " pending payouts");

            logger.info("✅ Processed all {} pending payouts", processedCount);
            return "redirect:/admin/earnings/payouts";
        } catch (Exception e) {
            logger.error("❌ Error processing all payouts: {}", e.getMessage());
            model.addAttribute("error", "Failed to process payouts: " + e.getMessage());
            return "redirect:/admin/earnings/payouts";
        }
    }

    // ✅ Earnings by Owner
    @GetMapping("/by-owner/{ownerId}")
    public String earningsByOwner(@PathVariable Long ownerId, Model model) {
        try {
            List<AdminEarnings> ownerEarnings = adminEarningsService.getEarningsByOwner(ownerId);
            Map<String, Object> stats = adminEarningsService.getDashboardStatistics();

            model.addAttribute("ownerEarnings", ownerEarnings);
            model.addAttribute("stats", stats);
            model.addAttribute("ownerId", ownerId);

            logger.info("👤 Loaded earnings for owner: {} - {} records", ownerId, ownerEarnings.size());
            return "admin/earnings-by-owner";
        } catch (Exception e) {
            logger.error("❌ Error loading earnings for owner {}: {}", ownerId, e.getMessage());
            model.addAttribute("error", "Unable to load owner earnings");
            return "error";
        }
    }

    // ✅ API: Get Earnings Statistics (for charts)
    @GetMapping("/api/statistics")
    @ResponseBody
    public Map<String, Object> getEarningsStatistics() {
        Map<String, Object> response = new HashMap<>();
        try {
            Map<String, Object> stats = adminEarningsService.getDashboardStatistics();
            response.put("success", true);
            response.put("statistics", stats);
            logger.debug("📊 API: Sent earnings statistics");
        } catch (Exception e) {
            response.put("success", false);
            response.put("error", e.getMessage());
            logger.error("❌ API Error getting earnings statistics: {}", e.getMessage());
        }
        return response;
    }

    // ✅ API: Get Recent Earnings
    @GetMapping("/api/recent")
    @ResponseBody
    public Map<String, Object> getRecentEarnings() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<AdminEarnings> recentEarnings = adminEarningsService.getRecentEarnings(10);
            response.put("success", true);
            response.put("earnings", recentEarnings);
            logger.debug("📊 API: Sent {} recent earnings", recentEarnings.size());
        } catch (Exception e) {
            response.put("success", false);
            response.put("error", e.getMessage());
            logger.error("❌ API Error getting recent earnings: {}", e.getMessage());
        }
        return response;
    }

    // ✅ NEW: View all earnings
    @GetMapping("/all")
    public String viewAllEarnings(Model model) {
        try {
            List<AdminEarnings> allEarnings = adminEarningsService.getAllEarnings();
            Map<String, Object> stats = adminEarningsService.getDashboardStatistics();

            model.addAttribute("allEarnings", allEarnings);
            model.addAttribute("stats", stats);
            model.addAttribute("today", LocalDate.now());

            logger.info("📋 Loaded all earnings - {} records", allEarnings.size());
            return "admin/all-earnings";
        } catch (Exception e) {
            logger.error("❌ Error loading all earnings: {}", e.getMessage());
            model.addAttribute("error", "Unable to load all earnings");
            return "error";
        }
    }
}