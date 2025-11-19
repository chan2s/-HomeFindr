package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Transaction;
import com.Sytem.HomeFindr.entity.Wallet;
import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.TransactionRepository;
import com.Sytem.HomeFindr.repository.WalletRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class TransactionService {

    private static final Logger logger = LoggerFactory.getLogger(TransactionService.class);

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private WalletService walletService;

    @Autowired
    private UserService userService;

    @Autowired
    private BookingService bookingService;

    // ✅ Get all transactions with filters
    public List<Transaction> getTransactionsByFilters(LocalDateTime startDate, LocalDateTime endDate,
            String paymentMethod, String status) {
        try {
            List<Transaction> transactions;

            if (paymentMethod != null && !paymentMethod.isEmpty() && status != null && !status.isEmpty()) {
                // Filter by both payment method and status - using separate queries
                List<Transaction> byType = transactionRepository.findByTypeAndCreatedAtBetween(
                        Transaction.TransactionType.valueOf(paymentMethod), startDate, endDate);
                transactions = new ArrayList<>();
                for (Transaction t : byType) {
                    if (t.getStatus() == Transaction.TransactionStatus.valueOf(status)) {
                        transactions.add(t);
                    }
                }
                // Sort by creation date desc
                transactions.sort((t1, t2) -> t2.getCreatedAt().compareTo(t1.getCreatedAt()));
            } else if (paymentMethod != null && !paymentMethod.isEmpty()) {
                // Filter by payment method only
                transactions = transactionRepository.findByTypeAndCreatedAtBetween(
                        Transaction.TransactionType.valueOf(paymentMethod), startDate, endDate);
            } else if (status != null && !status.isEmpty()) {
                // Filter by status only
                transactions = transactionRepository.findByStatusAndCreatedAtBetween(
                        Transaction.TransactionStatus.valueOf(status), startDate, endDate);
            } else {
                // No filters, get all transactions in date range
                transactions = transactionRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(startDate, endDate);
            }

            logger.info("✅ Loaded {} transactions with filters", transactions.size());
            return transactions;
        } catch (Exception e) {
            logger.error("❌ Error filtering transactions: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ Get transaction by ID
    public Optional<Transaction> getTransactionById(Long id) {
        return transactionRepository.findById(id);
    }

    // ✅ Get transactions by user ID
    public List<Transaction> getTransactionsByUserId(Long userId) {
        try {
            Optional<Wallet> walletOpt = walletRepository.findByUserId(userId);
            if (walletOpt.isPresent()) {
                return transactionRepository.findByWalletIdOrderByCreatedAtDesc(walletOpt.get().getId());
            }
            return new ArrayList<>();
        } catch (Exception e) {
            logger.error("❌ Error getting transactions for user {}: {}", userId, e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ Get payment statistics
    public Map<String, Object> getPaymentStatistics(LocalDateTime startDate, LocalDateTime endDate) {
        Map<String, Object> stats = new HashMap<>();

        try {
            List<Transaction> transactions = transactionRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(startDate,
                    endDate);

            // Total amounts by type
            BigDecimal totalDeposits = BigDecimal.ZERO;
            BigDecimal totalWithdrawals = BigDecimal.ZERO;
            BigDecimal totalPayments = BigDecimal.ZERO;
            BigDecimal totalRefunds = BigDecimal.ZERO;
            BigDecimal totalCommission = BigDecimal.ZERO;

            Map<Transaction.TransactionType, Long> typeCounts = new HashMap<>();
            Map<Transaction.TransactionStatus, Long> statusCounts = new HashMap<>();

            for (Transaction transaction : transactions) {
                switch (transaction.getType()) {
                    case DEPOSIT:
                        totalDeposits = totalDeposits.add(transaction.getAmount());
                        break;
                    case WITHDRAWAL:
                        totalWithdrawals = totalWithdrawals.add(transaction.getAmount());
                        break;
                    case PAYMENT:
                        totalPayments = totalPayments.add(transaction.getAmount());
                        break;
                    case REFUND:
                        totalRefunds = totalRefunds.add(transaction.getAmount());
                        break;
                    case COMMISSION_EARNED:
                        totalCommission = totalCommission.add(transaction.getAmount());
                        break;
                    case RESERVATION_FEE:
                        totalCommission = totalCommission.add(transaction.getAmount()); // Reservation fees are
                                                                                        // commission
                        break;
                }

                // Count by type
                typeCounts.merge(transaction.getType(), 1L, Long::sum);
                statusCounts.merge(transaction.getStatus(), 1L, Long::sum);
            }

            stats.put("totalTransactions", transactions.size());
            stats.put("totalDeposits", totalDeposits);
            stats.put("totalWithdrawals", totalWithdrawals);
            stats.put("totalPayments", totalPayments);
            stats.put("totalRefunds", totalRefunds);
            stats.put("totalCommission", totalCommission);
            stats.put("netRevenue", totalPayments.add(totalCommission).subtract(totalRefunds));
            stats.put("typeCounts", typeCounts);
            stats.put("statusCounts", statusCounts);
            stats.put("period", startDate.toLocalDate() + " to " + endDate.toLocalDate());

            logger.info("📊 Payment statistics calculated: {} transactions", transactions.size());
        } catch (Exception e) {
            logger.error("❌ Error calculating payment statistics: {}", e.getMessage());
            // Initialize with zeros
            stats.put("totalTransactions", 0);
            stats.put("totalDeposits", BigDecimal.ZERO);
            stats.put("totalWithdrawals", BigDecimal.ZERO);
            stats.put("totalPayments", BigDecimal.ZERO);
            stats.put("totalRefunds", BigDecimal.ZERO);
            stats.put("totalCommission", BigDecimal.ZERO);
            stats.put("netRevenue", BigDecimal.ZERO);
            stats.put("typeCounts", new HashMap<>());
            stats.put("statusCounts", new HashMap<>());
        }

        return stats;
    }

    // ✅ Get user payment statistics
    public Map<String, Object> getUserPaymentStatistics(Long userId) {
        Map<String, Object> stats = new HashMap<>();

        try {
            List<Transaction> userTransactions = getTransactionsByUserId(userId);

            BigDecimal totalSpent = userTransactions.stream()
                    .filter(t -> t.getType() == Transaction.TransactionType.PAYMENT)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal totalRefunded = userTransactions.stream()
                    .filter(t -> t.getType() == Transaction.TransactionType.REFUND)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            long totalBookings = userTransactions.stream()
                    .filter(t -> t.getBooking() != null)
                    .count();

            long successfulPayments = userTransactions.stream()
                    .filter(t -> t.getType() == Transaction.TransactionType.PAYMENT &&
                            t.getStatus() == Transaction.TransactionStatus.COMPLETED)
                    .count();

            stats.put("totalTransactions", userTransactions.size());
            stats.put("totalSpent", totalSpent);
            stats.put("totalRefunded", totalRefunded);
            stats.put("totalBookings", totalBookings);
            stats.put("successfulPayments", successfulPayments);
            stats.put("netSpent", totalSpent.subtract(totalRefunded));

        } catch (Exception e) {
            logger.error("❌ Error calculating user payment statistics: {}", e.getMessage());
            stats.put("totalTransactions", 0);
            stats.put("totalSpent", BigDecimal.ZERO);
            stats.put("totalRefunded", BigDecimal.ZERO);
            stats.put("totalBookings", 0);
            stats.put("successfulPayments", 0);
            stats.put("netSpent", BigDecimal.ZERO);
        }

        return stats;
    }

    // ✅ Export transactions to CSV
    public String exportTransactionsToCsv(LocalDateTime startDate, LocalDateTime endDate) {
        try {
            List<Transaction> transactions = transactionRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(startDate,
                    endDate);

            StringBuilder csv = new StringBuilder();
            // Header
            csv.append("Transaction ID,Date,Type,Status,Amount,User Email,Description,Reference Number,Booking ID\n");

            // Data
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            for (Transaction transaction : transactions) {
                String userEmail = "N/A";
                if (transaction.getWallet() != null && transaction.getWallet().getUser() != null) {
                    userEmail = transaction.getWallet().getUser().getEmail();
                }

                String bookingId = "N/A";
                if (transaction.getBooking() != null) {
                    bookingId = transaction.getBooking().getId().toString();
                }

                csv.append(String.format("%d,%s,%s,%s,%.2f,%s,%s,%s,%s\n",
                        transaction.getId(),
                        transaction.getCreatedAt().format(formatter),
                        transaction.getType(),
                        transaction.getStatus(),
                        transaction.getAmount().doubleValue(),
                        userEmail,
                        escapeCsv(transaction.getDescription()),
                        transaction.getReferenceNumber() != null ? transaction.getReferenceNumber() : "N/A",
                        bookingId));
            }

            logger.info("✅ Exported {} transactions to CSV", transactions.size());
            return csv.toString();
        } catch (Exception e) {
            logger.error("❌ Error exporting transactions to CSV: {}", e.getMessage());
            return "Error generating CSV: " + e.getMessage();
        }
    }

    // ✅ Update transaction status
    @Transactional
    public Transaction updateTransactionStatus(Long transactionId, Transaction.TransactionStatus newStatus) {
        try {
            Transaction transaction = transactionRepository.findById(transactionId)
                    .orElseThrow(() -> new RuntimeException("Transaction not found"));

            transaction.setStatus(newStatus);
            Transaction updatedTransaction = transactionRepository.save(transaction);

            logger.info("✅ Updated transaction {} status to {}", transactionId, newStatus);
            return updatedTransaction;
        } catch (Exception e) {
            logger.error("❌ Error updating transaction status {}: {}", transactionId, e.getMessage());
            throw new RuntimeException("Failed to update transaction status: " + e.getMessage());
        }
    }

    // ✅ Process refund
    @Transactional
    public Transaction processRefund(Long transactionId, String refundReason) {
        try {
            Transaction originalTransaction = transactionRepository.findById(transactionId)
                    .orElseThrow(() -> new RuntimeException("Transaction not found"));

            if (originalTransaction.getType() != Transaction.TransactionType.PAYMENT) {
                throw new RuntimeException("Can only refund payment transactions");
            }

            if (originalTransaction.getStatus() != Transaction.TransactionStatus.COMPLETED) {
                throw new RuntimeException("Can only refund completed transactions");
            }

            // Create refund transaction
            Transaction refundTransaction = Transaction.builder()
                    .wallet(originalTransaction.getWallet())
                    .type(Transaction.TransactionType.REFUND)
                    .amount(originalTransaction.getAmount())
                    .balanceAfter(originalTransaction.getWallet().getBalance().add(originalTransaction.getAmount()))
                    .description("Refund: " + (refundReason != null ? refundReason : "No reason provided"))
                    .status(Transaction.TransactionStatus.COMPLETED)
                    .booking(originalTransaction.getBooking())
                    .referenceNumber("REFUND_" + originalTransaction.getReferenceNumber())
                    .build();

            // Update wallet balance
            Wallet wallet = originalTransaction.getWallet();
            wallet.deposit(originalTransaction.getAmount());
            walletRepository.save(wallet);

            Transaction savedRefund = transactionRepository.save(refundTransaction);

            logger.info("✅ Processed refund for transaction {}: ₱{}", transactionId, originalTransaction.getAmount());
            return savedRefund;
        } catch (Exception e) {
            logger.error("❌ Error processing refund for transaction {}: {}", transactionId, e.getMessage());
            throw new RuntimeException("Failed to process refund: " + e.getMessage());
        }
    }

    // ✅ Helper method to escape CSV values
    private String escapeCsv(String value) {
        if (value == null)
            return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    // ✅ Get recent transactions
    public List<Transaction> getRecentTransactions(int limit) {
        return transactionRepository.findTopByOrderByCreatedAtDesc(limit);
    }

    // ✅ Get transactions by type
    public List<Transaction> getTransactionsByType(Transaction.TransactionType type) {
        return transactionRepository.findByTypeOrderByCreatedAtDesc(type);
    }

    // ✅ Get transactions by status
    public List<Transaction> getTransactionsByStatus(Transaction.TransactionStatus status) {
        return transactionRepository.findByStatusOrderByCreatedAtDesc(status);
    }
}