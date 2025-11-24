package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.AdminEarnings;
import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.AdminEarningsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate; // Add this line
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdminEarningsService {

    private static final Logger logger = LoggerFactory.getLogger(AdminEarningsService.class);

    @Autowired
    private AdminEarningsRepository adminEarningsRepository;

    @Autowired
    private WalletService walletService;

    @Autowired
    private UserService userService;

    @Autowired
    private PropertyService propertyService;

    @Transactional
    public AdminEarnings createEarningsRecord(Booking booking) {
        try {
            // ✅ FIXED: For boarding houses, owner payout is ZERO and status is
            // NOT_APPLICABLE
            BigDecimal ownerPayout;
            AdminEarnings.PayoutStatus payoutStatus;

            if (booking.isBoardingHouseReservation()) {
                ownerPayout = BigDecimal.ZERO;
                payoutStatus = AdminEarnings.PayoutStatus.NOT_APPLICABLE;
                logger.info("🏠 Boarding house earnings - Commission: ₱{}, No owner payout",
                        booking.getCommissionAmount());
            } else {
                ownerPayout = booking.getOwnerEarnings();
                payoutStatus = AdminEarnings.PayoutStatus.PENDING;
                logger.info("🏨 Hotel earnings - Commission: ₱{}, Owner payout: ₱{}",
                        booking.getCommissionAmount(), ownerPayout);
            }

            AdminEarnings earnings = AdminEarnings.builder()
                    .bookingId(booking.getId())
                    .propertyId(booking.getProperty().getId())
                    .ownerId(booking.getProperty().getOwner().getId())
                    .guestId(booking.getUser().getId())
                    .propertyType(booking.getProperty().getPropertyType())
                    .totalAmount(booking.getTotalPrice())
                    .commissionAmount(booking.getCommissionAmount())
                    .ownerPayout(ownerPayout)
                    .payoutStatus(payoutStatus)
                    .transactionDate(LocalDateTime.now())
                    .build();

            AdminEarnings savedEarnings = adminEarningsRepository.save(earnings);

            logger.info(
                    "💰 Created earnings record - Booking: {}, Type: {}, Commission: ₱{}, Owner Payout: ₱{}, Status: {}",
                    booking.getId(),
                    booking.isBoardingHouseReservation() ? "BOARDING_HOUSE" : "HOTEL",
                    booking.getCommissionAmount(),
                    ownerPayout,
                    payoutStatus);

            return savedEarnings;
        } catch (Exception e) {
            logger.error("❌ Error creating earnings record for booking {}: {}",
                    booking.getId(), e.getMessage());
            throw new RuntimeException("Failed to create earnings record: " + e.getMessage());
        }
    }

    // ✅ FIXED: Only get hotel payouts (boarding houses have no payouts)
    public List<AdminEarnings> getPendingPayouts() {
        return adminEarningsRepository.findByPayoutStatus(AdminEarnings.PayoutStatus.PENDING);
    }

    public List<AdminEarnings> getRecentEarnings(int limit) {
        return adminEarningsRepository.findTopByOrderByTransactionDateDesc(limit);
    }

    public List<AdminEarnings> getAllEarnings() {
        return adminEarningsRepository.findAll();
    }

    public List<AdminEarnings> getEarningsByDateRange(LocalDateTime start, LocalDateTime end) {
        return adminEarningsRepository.findEarningsBetweenDates(start, end);
    }

    public List<AdminEarnings> getEarningsByOwner(Long ownerId) {
        return adminEarningsRepository.findByOwnerId(ownerId);
    }

    public BigDecimal getTotalCommission() {
        return adminEarningsRepository.sumCommissionAmount() != null ? adminEarningsRepository.sumCommissionAmount()
                : BigDecimal.ZERO;
    }

    // ✅ FIXED: Get hotel commission - ONLY HOTEL TYPE
    public BigDecimal getHotelCommission() {
        return adminEarningsRepository.sumCommissionByPropertyTypes(
                List.of(Property.PropertyType.HOTEL)) != null ? adminEarningsRepository.sumCommissionByPropertyTypes(
                        List.of(Property.PropertyType.HOTEL))
                        : BigDecimal.ZERO;
    }

    // ✅ FIXED: Get boarding house commission - ONLY BOARDING_HOUSE TYPE
    public BigDecimal getBoardingHouseCommission() {
        return adminEarningsRepository.sumCommissionByPropertyTypes(
                List.of(Property.PropertyType.BOARDING_HOUSE)) != null
                        ? adminEarningsRepository.sumCommissionByPropertyTypes(
                                List.of(Property.PropertyType.BOARDING_HOUSE))
                        : BigDecimal.ZERO;
    }

    public BigDecimal getMonthlyCommission() {
        LocalDateTime startOfMonth = LocalDateTime.now().withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0);
        return adminEarningsRepository.sumCommissionSinceDate(startOfMonth) != null
                ? adminEarningsRepository.sumCommissionSinceDate(startOfMonth)
                : BigDecimal.ZERO;
    }

    public BigDecimal getWeeklyCommission() {
        LocalDateTime startOfWeek = LocalDateTime.now().minusDays(7);
        return adminEarningsRepository.sumCommissionSinceDate(startOfWeek) != null
                ? adminEarningsRepository.sumCommissionSinceDate(startOfWeek)
                : BigDecimal.ZERO;
    }

    // ✅ FIXED: Only count hotel payouts
    public BigDecimal getPendingPayoutAmount() {
        return adminEarningsRepository.sumPendingPayoutAmount() != null
                ? adminEarningsRepository.sumPendingPayoutAmount()
                : BigDecimal.ZERO;
    }

    // ✅ FIXED: Only count hotel payouts
    public long getPendingPayoutCount() {
        return adminEarningsRepository.countByPayoutStatus(AdminEarnings.PayoutStatus.PENDING);
    }

    @Transactional
    public AdminEarnings processPayout(Long earningsId) {
        Optional<AdminEarnings> earningsOpt = adminEarningsRepository.findById(earningsId);
        if (earningsOpt.isEmpty()) {
            throw new RuntimeException("Earnings record not found");
        }

        AdminEarnings earnings = earningsOpt.get();

        // ✅ ADD DEBUG LOGGING HERE
        logger.info("🔍 DEBUG - Processing payout for earnings ID: {}", earningsId);
        logger.info("🔍 DEBUG - Property Type: {}", earnings.getPropertyType());
        logger.info("🔍 DEBUG - Is Boarding House: {}", earnings.isBoardingHouseType());
        logger.info("🔍 DEBUG - Payout Status: {}", earnings.getPayoutStatus());
        logger.info("🔍 DEBUG - Owner Payout Amount: {}", earnings.getOwnerPayout());

        // ✅ FIXED: Only process payouts for hotels (boarding houses have no payouts)
        if (earnings.isBoardingHouseType()) {
            logger.error("❌ BLOCKED: Boarding house booking detected - Property Type: {}", earnings.getPropertyType());
            throw new RuntimeException("Boarding house bookings do not require payouts");
        }

        if (earnings.getPayoutStatus() != AdminEarnings.PayoutStatus.PENDING) {
            logger.error("❌ BLOCKED: Payout not in pending status - Current Status: {}", earnings.getPayoutStatus());
            throw new RuntimeException("Payout is not in pending status");
        }

        // ✅ NEW: Transfer funds from admin to owner wallet
        try {
            transferPayoutToOwner(earnings);
        } catch (Exception e) {
            logger.error("❌ Failed to transfer payout: {}", e.getMessage());
            throw new RuntimeException("Failed to process payout: " + e.getMessage());
        }

        earnings.setPayoutStatus(AdminEarnings.PayoutStatus.PAID);
        earnings.setPayoutDate(LocalDateTime.now());

        AdminEarnings updatedEarnings = adminEarningsRepository.save(earnings);

        logger.info("✅ SUCCESS: Processed payout for earnings record {} - Amount: ₱{} to owner {}",
                earningsId, earnings.getOwnerPayout(), earnings.getOwnerId());

        return updatedEarnings;
    }

    // ✅ NEW: Transfer payout amount from admin to owner wallet
    private void transferPayoutToOwner(AdminEarnings earnings) {
        try {
            // Get admin user
            User admin = userService.findAdminUser();
            if (admin == null) {
                throw new RuntimeException("Admin user not found");
            }

            // ✅ FIXED: Properly handle Optional<User> from getUserById
            Optional<User> ownerOpt = userService.getUserById(earnings.getOwnerId());
            if (ownerOpt.isEmpty()) {
                throw new RuntimeException("Owner user not found with ID: " + earnings.getOwnerId());
            }
            User owner = ownerOpt.get();

            BigDecimal payoutAmount = earnings.getOwnerPayout();
            if (payoutAmount == null || payoutAmount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new RuntimeException("Invalid payout amount: " + payoutAmount);
            }

            // Check if admin has sufficient balance
            BigDecimal adminBalance = walletService.getWalletBalance(admin.getId());
            if (adminBalance.compareTo(payoutAmount) < 0) {
                throw new RuntimeException(
                        "Insufficient admin balance. Available: ₱" + adminBalance + ", Required: ₱" + payoutAmount);
            }

            // Transfer from admin to owner
            // 1. Deduct from admin wallet
            walletService.deductFromWallet(admin.getId(), payoutAmount,
                    "Payout to owner " + owner.getEmail() + " for booking #" + earnings.getBookingId());

            // 2. Add to owner wallet
            walletService.addToWallet(owner.getId(), payoutAmount,
                    "Payout from HomeFindr for booking #" + earnings.getBookingId());

            logger.info("💰 Transferred ₱{} from admin to owner {} for booking {}",
                    payoutAmount, owner.getId(), earnings.getBookingId());

        } catch (Exception e) {
            logger.error("❌ Error transferring payout to owner: {}", e.getMessage());
            throw new RuntimeException("Failed to transfer payout: " + e.getMessage());
        }
    }

    // ✅ NEW: Process all pending payouts
    @Transactional
    public int processAllPendingPayouts() {
        try {
            List<AdminEarnings> pendingPayouts = getPendingPayouts();
            int processedCount = 0;
            int failedCount = 0;

            for (AdminEarnings earnings : pendingPayouts) {
                try {
                    processPayout(earnings.getId());
                    processedCount++;
                    logger.info("✅ Successfully processed payout for earnings ID: {}", earnings.getId());
                } catch (Exception e) {
                    failedCount++;
                    logger.error("❌ Failed to process payout for earnings ID {}: {}", earnings.getId(), e.getMessage());
                    // Continue with other payouts even if one fails
                }
            }

            logger.info("✅ Processed {} payouts successfully, {} failed", processedCount, failedCount);
            return processedCount;
        } catch (Exception e) {
            logger.error("❌ Error processing all pending payouts: {}", e.getMessage());
            return 0;
        }
    }

    // ✅ NEW: Get payout statistics for a specific owner
    public Map<String, Object> getOwnerPayoutStatistics(Long ownerId) {
        Map<String, Object> stats = new HashMap<>();

        List<AdminEarnings> ownerEarnings = getEarningsByOwner(ownerId);

        BigDecimal totalPayouts = ownerEarnings.stream()
                .filter(earning -> earning.getPayoutStatus() == AdminEarnings.PayoutStatus.PAID)
                .map(AdminEarnings::getOwnerPayout)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal pendingPayouts = ownerEarnings.stream()
                .filter(earning -> earning.getPayoutStatus() == AdminEarnings.PayoutStatus.PENDING)
                .map(AdminEarnings::getOwnerPayout)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long totalBookings = ownerEarnings.stream()
                .filter(earning -> earning.isHotelType())
                .count();

        long paidPayouts = ownerEarnings.stream()
                .filter(earning -> earning.getPayoutStatus() == AdminEarnings.PayoutStatus.PAID)
                .count();

        stats.put("totalPayouts", totalPayouts);
        stats.put("pendingPayouts", pendingPayouts);
        stats.put("totalBookings", totalBookings);
        stats.put("paidPayouts", paidPayouts);

        return stats;
    }

    // ✅ NEW: Get dashboard statistics
    public Map<String, Object> getDashboardStatistics() {
        Map<String, Object> stats = new HashMap<>();

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfMonth = now.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0);
        LocalDateTime startOfWeek = now.minusDays(7).withHour(0).withMinute(0).withSecond(0);
        LocalDateTime startOfDay = now.withHour(0).withMinute(0).withSecond(0);

        // Total commission
        BigDecimal totalCommission = adminEarningsRepository.findTotalCommissionBetweenDates(
                LocalDateTime.of(2020, 1, 1, 0, 0), now);
        BigDecimal monthlyCommission = adminEarningsRepository.findTotalCommissionBetweenDates(startOfMonth, now);
        BigDecimal weeklyCommission = adminEarningsRepository.findTotalCommissionBetweenDates(startOfWeek, now);
        BigDecimal dailyCommission = adminEarningsRepository.findTotalCommissionBetweenDates(startOfDay, now);

        // Paid commission
        BigDecimal totalPaidCommission = adminEarningsRepository.findPaidCommissionBetweenDates(
                LocalDateTime.of(2020, 1, 1, 0, 0), now);

        // Pending payouts
        BigDecimal pendingPayoutAmount = adminEarningsRepository.findPendingPayoutAmount();
        Long pendingPayoutCount = adminEarningsRepository.countPendingPayouts();

        // ✅ FIXED: Property type breakdown - ONLY HOTEL and BOARDING_HOUSE
        BigDecimal hotelCommission = adminEarningsRepository.findCommissionByPropertyTypeBetweenDates(
                Property.PropertyType.HOTEL, LocalDateTime.of(2020, 1, 1, 0, 0), now);
        BigDecimal boardingHouseCommission = adminEarningsRepository.findCommissionByPropertyTypeBetweenDates(
                Property.PropertyType.BOARDING_HOUSE, LocalDateTime.of(2020, 1, 1, 0, 0), now);

        stats.put("totalCommission", totalCommission != null ? totalCommission : BigDecimal.ZERO);
        stats.put("monthlyCommission", monthlyCommission != null ? monthlyCommission : BigDecimal.ZERO);
        stats.put("weeklyCommission", weeklyCommission != null ? weeklyCommission : BigDecimal.ZERO);
        stats.put("dailyCommission", dailyCommission != null ? dailyCommission : BigDecimal.ZERO);
        stats.put("totalPaidCommission", totalPaidCommission != null ? totalPaidCommission : BigDecimal.ZERO);
        stats.put("pendingPayoutAmount", pendingPayoutAmount != null ? pendingPayoutAmount : BigDecimal.ZERO);
        stats.put("pendingPayoutCount", pendingPayoutCount != null ? pendingPayoutCount : 0);
        stats.put("hotelCommission", hotelCommission != null ? hotelCommission : BigDecimal.ZERO);
        stats.put("boardingHouseCommission",
                boardingHouseCommission != null ? boardingHouseCommission : BigDecimal.ZERO);

        return stats;
    }

    // ✅ NEW: Check if property type is hotel (for payout eligibility)
    public boolean isHotelPropertyType(Property.PropertyType propertyType) {
        return propertyType == Property.PropertyType.HOTEL;
    }

    // ✅ NEW: Check if property type is boarding house (no payouts)
    public boolean isBoardingHousePropertyType(Property.PropertyType propertyType) {
        return propertyType == Property.PropertyType.BOARDING_HOUSE;
    }

    // ✅ NEW: Get earnings by booking ID
    public List<AdminEarnings> getEarningsByBookingId(Long bookingId) {
        return adminEarningsRepository.findByBookingId(bookingId);
    }

    // ✅ NEW: Update payout status
    @Transactional
    public AdminEarnings updatePayoutStatus(Long earningsId, AdminEarnings.PayoutStatus newStatus) {
        Optional<AdminEarnings> earningsOpt = adminEarningsRepository.findById(earningsId);
        if (earningsOpt.isEmpty()) {
            throw new RuntimeException("Earnings record not found");
        }

        AdminEarnings earnings = earningsOpt.get();
        earnings.setPayoutStatus(newStatus);
        earnings.setUpdatedAt(LocalDateTime.now());

        if (newStatus == AdminEarnings.PayoutStatus.PAID) {
            earnings.setPayoutDate(LocalDateTime.now());
        }

        return adminEarningsRepository.save(earnings);
    }

    // ✅ NEW: Force process payout (bypass checks for testing)
    @Transactional
    public AdminEarnings forceProcessPayout(Long earningsId) {
        Optional<AdminEarnings> earningsOpt = adminEarningsRepository.findById(earningsId);
        if (earningsOpt.isEmpty()) {
            throw new RuntimeException("Earnings record not found");
        }

        AdminEarnings earnings = earningsOpt.get();

        logger.warn("⚠️ FORCE PROCESSING payout for earnings ID: {}", earningsId);
        logger.warn("⚠️ Property Type: {}", earnings.getPropertyType());
        logger.warn("⚠️ Owner Payout: {}", earnings.getOwnerPayout());

        // Transfer funds from admin to owner wallet
        transferPayoutToOwner(earnings);

        earnings.setPayoutStatus(AdminEarnings.PayoutStatus.PAID);
        earnings.setPayoutDate(LocalDateTime.now());

        AdminEarnings updatedEarnings = adminEarningsRepository.save(earnings);

        logger.info("✅ FORCE SUCCESS: Processed payout for earnings record {} - Amount: ₱{} to owner {}",
                earningsId, earnings.getOwnerPayout(), earnings.getOwnerId());

        return updatedEarnings;
    }

    // ✅ NEW: Statistics DTO
    public static class EarningsStats {
        private BigDecimal totalCommission;
        private BigDecimal hotelCommission;
        private BigDecimal boardingHouseCommission;
        private BigDecimal monthlyCommission;
        private BigDecimal weeklyCommission;
        private BigDecimal pendingPayoutAmount;
        private long pendingPayoutCount;

        // Getters and Setters
        public BigDecimal getTotalCommission() {
            return totalCommission;
        }

        public void setTotalCommission(BigDecimal totalCommission) {
            this.totalCommission = totalCommission;
        }

        public BigDecimal getHotelCommission() {
            return hotelCommission;
        }

        public void setHotelCommission(BigDecimal hotelCommission) {
            this.hotelCommission = hotelCommission;
        }

        public BigDecimal getBoardingHouseCommission() {
            return boardingHouseCommission;
        }

        public void setBoardingHouseCommission(BigDecimal boardingHouseCommission) {
            this.boardingHouseCommission = boardingHouseCommission;
        }

        public BigDecimal getMonthlyCommission() {
            return monthlyCommission;
        }

        public void setMonthlyCommission(BigDecimal monthlyCommission) {
            this.monthlyCommission = monthlyCommission;
        }

        public BigDecimal getWeeklyCommission() {
            return weeklyCommission;
        }

        public void setWeeklyCommission(BigDecimal weeklyCommission) {
            this.weeklyCommission = weeklyCommission;
        }

        public BigDecimal getPendingPayoutAmount() {
            return pendingPayoutAmount;
        }

        public void setPendingPayoutAmount(BigDecimal pendingPayoutAmount) {
            this.pendingPayoutAmount = pendingPayoutAmount;
        }

        public long getPendingPayoutCount() {
            return pendingPayoutCount;
        }

        public void setPendingPayoutCount(long pendingPayoutCount) {
            this.pendingPayoutCount = pendingPayoutCount;
        }
    }

    // ✅ NEW: For earnings graphs feature
    public Map<String, Object> getPropertyEarningsData(Long ownerId, Long propertyId, String period) {
        Map<String, Object> result = new HashMap<>();

        try {
            logger.info("📊 Loading earnings data for ownerId={}, propertyId={}, period={}", ownerId, propertyId,
                    period);

            List<AdminEarnings> earnings;

            // ✅ FIX: Handle null or empty propertyId
            if (propertyId != null && propertyId > 0) {
                logger.info("🏠 Filtering by specific property: {}", propertyId);
                earnings = adminEarningsRepository.findByOwnerIdAndPropertyId(ownerId, propertyId);
            } else {
                logger.info("🏠 Loading all properties for owner");
                earnings = getEarningsByOwner(ownerId);
            }

            logger.info("📈 Found {} earnings records", earnings.size());

            // Filter by period and group data
            Map<String, BigDecimal> earningsByPeriod = new LinkedHashMap<>();
            Map<String, BigDecimal> commissionByPeriod = new LinkedHashMap<>();

            LocalDateTime now = LocalDateTime.now();
            LocalDateTime startDate;

            switch (period.toLowerCase()) {
                case "week":
                    startDate = now.minusDays(7);
                    break;
                case "month":
                    startDate = now.minusMonths(1);
                    break;
                case "year":
                    startDate = now.minusYears(1);
                    break;
                default:
                    startDate = now.minusMonths(1);
            }

            // Filter earnings by date range and group by period
            List<AdminEarnings> filteredEarnings = earnings.stream()
                    .filter(e -> e.getTransactionDate() != null &&
                            e.getTransactionDate().isAfter(startDate))
                    .collect(Collectors.toList());

            logger.info("📅 Filtered to {} earnings in date range", filteredEarnings.size());

            // Group by period
            for (AdminEarnings earning : filteredEarnings) {
                String periodKey = getPeriodKey(earning.getTransactionDate(), period);

                // Only include paid earnings in total
                if (earning.getPayoutStatus() == AdminEarnings.PayoutStatus.PAID) {
                    BigDecimal currentEarnings = earningsByPeriod.getOrDefault(periodKey, BigDecimal.ZERO);
                    earningsByPeriod.put(periodKey, currentEarnings.add(earning.getOwnerPayout()));
                }

                // Include all commission
                BigDecimal currentCommission = commissionByPeriod.getOrDefault(periodKey, BigDecimal.ZERO);
                commissionByPeriod.put(periodKey, currentCommission.add(earning.getCommissionAmount()));
            }

            // Fill in missing periods with zero
            Map<String, BigDecimal> filledEarnings = fillMissingPeriods(earningsByPeriod, period);
            Map<String, BigDecimal> filledCommission = fillMissingPeriods(commissionByPeriod, period);

            result.put("labels", new ArrayList<>(filledEarnings.keySet()));
            result.put("earnings", new ArrayList<>(filledEarnings.values()));
            result.put("commission", new ArrayList<>(filledCommission.values()));
            result.put("totalEarnings", filledEarnings.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
            result.put("totalCommission", filledCommission.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));

            logger.info("✅ Successfully generated earnings data");

        } catch (Exception e) {
            logger.error("❌ Error generating earnings data: {}", e.getMessage(), e);
            result.put("error", "Failed to generate earnings data: " + e.getMessage());
        }

        return result;
    }

    // ✅ NEW: For earnings graphs feature
    public Map<String, Object> getPropertyEarningsBreakdown(Long ownerId) {
        Map<String, Object> result = new HashMap<>();

        try {
            logger.info("📊 Loading property breakdown for ownerId={}", ownerId);

            List<Property> properties = propertyService.getPropertiesByOwner(ownerId);
            logger.info("🏠 Found {} properties", properties.size());

            List<Map<String, Object>> propertyStats = new ArrayList<>();

            for (Property property : properties) {
                try {
                    Map<String, Object> stats = new HashMap<>();
                    List<AdminEarnings> propertyEarnings = adminEarningsRepository.findByOwnerIdAndPropertyId(ownerId,
                            property.getId());

                    logger.info("📈 Property '{}' has {} earnings records", property.getTitle(),
                            propertyEarnings.size());

                    BigDecimal totalEarnings = propertyEarnings.stream()
                            .filter(e -> e.getPayoutStatus() == AdminEarnings.PayoutStatus.PAID)
                            .map(AdminEarnings::getOwnerPayout)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    BigDecimal pendingEarnings = propertyEarnings.stream()
                            .filter(e -> e.getPayoutStatus() == AdminEarnings.PayoutStatus.PENDING)
                            .map(AdminEarnings::getOwnerPayout)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    BigDecimal totalCommission = propertyEarnings.stream()
                            .map(AdminEarnings::getCommissionAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    long totalBookings = propertyEarnings.size();

                    stats.put("propertyId", property.getId());
                    stats.put("propertyName", property.getTitle());
                    stats.put("propertyType", property.getPropertyType().toString());
                    stats.put("totalEarnings", totalEarnings);
                    stats.put("pendingEarnings", pendingEarnings);
                    stats.put("totalCommission", totalCommission);
                    stats.put("totalBookings", totalBookings);

                    propertyStats.add(stats);

                } catch (Exception e) {
                    logger.error("❌ Error processing property {}: {}", property.getId(), e.getMessage());
                }
            }

            result.put("properties", propertyStats);
            logger.info("✅ Successfully generated property breakdown");

        } catch (Exception e) {
            logger.error("❌ Error generating property breakdown: {}", e.getMessage(), e);
            result.put("error", "Failed to generate property breakdown: " + e.getMessage());
        }

        return result;
    }

    // ✅ NEW: Helper methods for earnings graphs feature
    private String getPeriodKey(LocalDateTime date, String period) {
        switch (period.toLowerCase()) {
            case "week":
                return date.getDayOfWeek().toString().substring(0, 3);
            case "month":
                return "Week " + ((date.getDayOfMonth() - 1) / 7 + 1);
            case "year":
                return date.getMonth().toString().substring(0, 3);
            default:
                return date.toLocalDate().toString();
        }
    }

    // ✅ NEW: Helper methods for earnings graphs feature
    private Map<String, BigDecimal> fillMissingPeriods(Map<String, BigDecimal> data, String period) {
        Map<String, BigDecimal> filled = new LinkedHashMap<>();
        List<String> allPeriods = getAllPeriods(period);

        for (String periodKey : allPeriods) {
            filled.put(periodKey, data.getOrDefault(periodKey, BigDecimal.ZERO));
        }

        return filled;
    }

    // ✅ NEW: Helper methods for earnings graphs feature
    private List<String> getAllPeriods(String period) {
        List<String> periods = new ArrayList<>();

        switch (period.toLowerCase()) {
            case "week":
                periods = Arrays.asList("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");
                break;
            case "month":
                periods = Arrays.asList("Week 1", "Week 2", "Week 3", "Week 4");
                break;
            case "year":
                periods = Arrays.asList("JAN", "FEB", "MAR", "APR", "MAY", "JUN",
                        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");
                break;
            default:
                for (int i = 6; i >= 0; i--) {
                    periods.add(LocalDate.now().minusDays(i).getDayOfWeek().toString().substring(0, 3));
                }
        }

        return periods;
    }
}