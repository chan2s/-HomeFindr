package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.*;
import com.Sytem.HomeFindr.repository.WalletRepository;
import com.Sytem.HomeFindr.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class WalletService {

    private static final Logger logger = LoggerFactory.getLogger(WalletService.class);

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private UserService userService;

    // ✅ NEW: Add to wallet method (alias for depositToWallet)
    @Transactional
    public Transaction addToWallet(Long userId, BigDecimal amount, String description) {
        try {
            User user = userService.getUserById(userId).orElse(null);
            String userRole = user != null ? user.getRole().name() : "UNKNOWN";
            logger.info("🔍 DEBUG WALLET - Adding ₱{} to {} (ID: {}) - {}",
                    amount, userRole, userId, description);
            return depositToWallet(userId, amount, description);
        } catch (Exception e) {
            logger.error("❌ Error in addToWallet for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to add to wallet: " + e.getMessage());
        }
    }

    // ✅ NEW: Deduct from wallet method (alias for withdrawFromWallet)
    @Transactional
    public Transaction deductFromWallet(Long userId, BigDecimal amount, String description) {
        return withdrawFromWallet(userId, amount, description);
    }

    // ✅ FIXED: Create wallet for user
    @Transactional
    public Wallet createWallet(User user) {
        try {
            Optional<Wallet> existingWallet = walletRepository.findByUserId(user.getId());
            if (existingWallet.isPresent()) {
                return existingWallet.get();
            }

            Wallet wallet = Wallet.builder()
                    .user(user)
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();

            Wallet savedWallet = walletRepository.save(wallet);
            logger.info("✅ Created wallet for user: {}", user.getEmail());
            return savedWallet;
        } catch (Exception e) {
            logger.error("❌ Error creating wallet for user {}: {}", user.getEmail(), e.getMessage());
            throw new RuntimeException("Failed to create wallet: " + e.getMessage());
        }
    }

    // ✅ FIXED: Get wallet by user ID
    public Wallet getWalletByUserId(Long userId) {
        try {
            Optional<Wallet> wallet = walletRepository.findByUserId(userId);
            if (wallet.isPresent()) {
                return wallet.get();
            } else {
                // Create wallet if it doesn't exist
                Optional<User> userOptional = userService.getUserById(userId);
                if (userOptional.isPresent()) {
                    return createWallet(userOptional.get());
                }
                throw new RuntimeException("User not found");
            }
        } catch (Exception e) {
            logger.error("❌ Error getting wallet for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to get wallet: " + e.getMessage());
        }
    }

    // ✅ FIXED: Deposit to wallet
    @Transactional
    public Transaction depositToWallet(Long userId, BigDecimal amount, String description) {
        try {
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new RuntimeException("Deposit amount must be positive");
            }

            Wallet wallet = getWalletByUserId(userId);
            BigDecimal oldBalance = wallet.getBalance();
            wallet.deposit(amount);

            Wallet updatedWallet = walletRepository.save(wallet);

            // Create transaction record
            Transaction transaction = Transaction.builder()
                    .wallet(updatedWallet)
                    .type(Transaction.TransactionType.DEPOSIT)
                    .amount(amount)
                    .balanceAfter(updatedWallet.getBalance())
                    .description(description)
                    .status(Transaction.TransactionStatus.COMPLETED)
                    .createdAt(LocalDateTime.now())
                    .build();

            Transaction savedTransaction = transactionRepository.save(transaction);
            logger.info("✅ Deposited {} to wallet for user {}. New balance: {}",
                    amount, userId, updatedWallet.getBalance());

            return savedTransaction;
        } catch (Exception e) {
            logger.error("❌ Error depositing to wallet for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to deposit: " + e.getMessage());
        }
    }

    // ✅ FIXED: Withdraw from wallet
    @Transactional
    public Transaction withdrawFromWallet(Long userId, BigDecimal amount, String description) {
        try {
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new RuntimeException("Withdrawal amount must be positive");
            }

            Wallet wallet = getWalletByUserId(userId);
            if (!wallet.hasSufficientBalance(amount)) {
                throw new RuntimeException("Insufficient balance");
            }

            BigDecimal oldBalance = wallet.getBalance();
            wallet.withdraw(amount);

            Wallet updatedWallet = walletRepository.save(wallet);

            // Create transaction record
            Transaction transaction = Transaction.builder()
                    .wallet(updatedWallet)
                    .type(Transaction.TransactionType.WITHDRAWAL)
                    .amount(amount)
                    .balanceAfter(updatedWallet.getBalance())
                    .description(description)
                    .status(Transaction.TransactionStatus.COMPLETED)
                    .createdAt(LocalDateTime.now())
                    .build();

            Transaction savedTransaction = transactionRepository.save(transaction);
            logger.info("✅ Withdrew {} from wallet for user {}. New balance: {}",
                    amount, userId, updatedWallet.getBalance());

            return savedTransaction;
        } catch (Exception e) {
            logger.error("❌ Error withdrawing from wallet for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to withdraw: " + e.getMessage());
        }
    }

    // ✅ FIXED: Process payment for booking
    @Transactional
    public Transaction processBookingPayment(Booking booking) {
        try {
            Wallet userWallet = getWalletByUserId(booking.getUser().getId());

            if (!userWallet.hasSufficientBalance(booking.getTotalPrice())) {
                throw new RuntimeException("Insufficient balance to complete booking");
            }

            // Process payment
            Transaction paymentTransaction = withdrawFromWallet(
                    booking.getUser().getId(),
                    booking.getTotalPrice(),
                    "Payment for booking #" + booking.getId() + " - " + booking.getProperty().getTitle());

            // Mark booking as paid
            booking.markAsPaid();
            booking.setAmountPaid(booking.getTotalPrice());

            // Update transaction with booking reference
            paymentTransaction.setBooking(booking);
            transactionRepository.save(paymentTransaction);

            logger.info("✅ Processed payment of {} for booking {}",
                    booking.getTotalPrice(), booking.getId());

            return paymentTransaction;
        } catch (Exception e) {
            logger.error("❌ Error processing payment for booking {}: {}", booking.getId(), e.getMessage());
            throw new RuntimeException("Payment failed: " + e.getMessage());
        }
    }

    // ✅ FIXED: Process refund for cancelled booking
    @Transactional
    public Transaction processBookingRefund(Booking booking) {
        try {
            BigDecimal refundAmount = booking.getRefundAmount();
            if (refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new RuntimeException("No refund amount available");
            }

            Transaction refundTransaction = depositToWallet(
                    booking.getUser().getId(),
                    refundAmount,
                    "Refund for cancelled booking #" + booking.getId());

            refundTransaction.setBooking(booking);
            refundTransaction.setType(Transaction.TransactionType.REFUND);
            transactionRepository.save(refundTransaction);

            // Update booking payment status
            booking.setPaymentStatus(Booking.PaymentStatus.REFUNDED);

            logger.info("✅ Processed refund of {} for booking {}", refundAmount, booking.getId());
            return refundTransaction;
        } catch (Exception e) {
            logger.error("❌ Error processing refund for booking {}: {}", booking.getId(), e.getMessage());
            throw new RuntimeException("Refund failed: " + e.getMessage());
        }
    }

    // ✅ FIXED: Get wallet balance
    public BigDecimal getWalletBalance(Long userId) {
        try {
            Wallet wallet = getWalletByUserId(userId);
            return wallet.getBalance();
        } catch (Exception e) {
            logger.error("❌ Error getting wallet balance for user {}: {}", userId, e.getMessage());
            return BigDecimal.ZERO;
        }
    }

    // ✅ FIXED: Get transaction history
    public List<Transaction> getTransactionHistory(Long userId) {
        try {
            Wallet wallet = getWalletByUserId(userId);
            return transactionRepository.findByWalletIdOrderByCreatedAtDesc(wallet.getId());
        } catch (Exception e) {
            logger.error("❌ Error getting transaction history for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to get transaction history: " + e.getMessage());
        }
    }

    // ✅ FIXED: Check if user has sufficient balance
    public boolean hasSufficientBalance(Long userId, BigDecimal amount) {
        try {
            Wallet wallet = getWalletByUserId(userId);
            return wallet.hasSufficientBalance(amount);
        } catch (Exception e) {
            logger.error("❌ Error checking balance for user {}: {}", userId, e.getMessage());
            return false;
        }
    }

    // ✅ FIXED: Get system wallet (admin wallet)
    public Wallet getSystemWallet() {
        try {
            // Assuming there's a system user with ID 1 or specific role
            Optional<User> systemUserOptional = userService.getUserById(1L);
            if (systemUserOptional.isEmpty()) {
                throw new RuntimeException("System user not found");
            }
            return getWalletByUserId(systemUserOptional.get().getId());
        } catch (Exception e) {
            logger.error("❌ Error getting system wallet: {}", e.getMessage());
            throw new RuntimeException("Failed to get system wallet: " + e.getMessage());
        }
    }

    // ✅ FIXED: Record commission earnings
    @Transactional
    public Transaction recordCommissionEarnings(Booking booking) {
        try {
            Wallet systemWallet = getSystemWallet();
            BigDecimal commissionAmount = booking.getCommissionAmount();

            systemWallet.deposit(commissionAmount);
            walletRepository.save(systemWallet);

            Transaction commissionTransaction = Transaction.builder()
                    .wallet(systemWallet)
                    .type(Transaction.TransactionType.COMMISSION_EARNED)
                    .amount(commissionAmount)
                    .balanceAfter(systemWallet.getBalance())
                    .description("Commission from booking #" + booking.getId())
                    .status(Transaction.TransactionStatus.COMPLETED)
                    .booking(booking)
                    .createdAt(LocalDateTime.now())
                    .build();

            Transaction savedTransaction = transactionRepository.save(commissionTransaction);
            logger.info("✅ Recorded commission earnings of {} from booking {}",
                    commissionAmount, booking.getId());

            return savedTransaction;
        } catch (Exception e) {
            logger.error("❌ Error recording commission earnings for booking {}: {}",
                    booking.getId(), e.getMessage());
            throw new RuntimeException("Failed to record commission: " + e.getMessage());
        }
    }

    // ✅ FIXED: Refund commission (when booking is cancelled with full refund)
    @Transactional
    public Transaction refundCommission(Booking booking) {
        try {
            Wallet systemWallet = getSystemWallet();
            BigDecimal commissionAmount = booking.getCommissionAmount();

            if (!systemWallet.hasSufficientBalance(commissionAmount)) {
                throw new RuntimeException("System has insufficient balance for commission refund");
            }

            systemWallet.withdraw(commissionAmount);
            walletRepository.save(systemWallet);

            Transaction refundTransaction = Transaction.builder()
                    .wallet(systemWallet)
                    .type(Transaction.TransactionType.COMMISSION_REFUND)
                    .amount(commissionAmount)
                    .balanceAfter(systemWallet.getBalance())
                    .description("Commission refund for cancelled booking #" + booking.getId())
                    .status(Transaction.TransactionStatus.COMPLETED)
                    .booking(booking)
                    .createdAt(LocalDateTime.now())
                    .build();

            Transaction savedTransaction = transactionRepository.save(refundTransaction);
            logger.info("✅ Refunded commission of {} for booking {}", commissionAmount, booking.getId());

            return savedTransaction;
        } catch (Exception e) {
            logger.error("❌ Error refunding commission for booking {}: {}", booking.getId(), e.getMessage());
            throw new RuntimeException("Failed to refund commission: " + e.getMessage());
        }
    }

    // In WalletService.java - Add this method to check for existing transactions
    public boolean hasTransactionForBooking(Long userId, Long bookingId, Transaction.TransactionType type) {
        try {
            List<Transaction> transactions = getTransactionHistory(userId);
            return transactions.stream()
                    .anyMatch(t -> t.getBooking() != null &&
                            t.getBooking().getId().equals(bookingId) &&
                            t.getType() == type);
        } catch (Exception e) {
            logger.error("❌ Error checking transactions for booking {}: {}", bookingId, e.getMessage());
            return false;
        }
    }
}