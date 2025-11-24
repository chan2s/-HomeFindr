package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.entity.Transaction;
import com.Sytem.HomeFindr.entity.Wallet;
import com.Sytem.HomeFindr.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class PaymentService {

    private static final Logger logger = LoggerFactory.getLogger(PaymentService.class);

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private AdminEarningsService adminEarningsService;

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    public static class GcashPaymentInstructions {
        private String gcashNumber;
        private String gcashName;
        private BigDecimal amount;
        private Long bookingId;
        private String qrCodeUrl;
        private long expiryMinutes;
        private String referenceNumber;

        public GcashPaymentInstructions(String gcashNumber, String gcashName, BigDecimal amount,
                Long bookingId, String qrCodeUrl, long expiryMinutes, String referenceNumber) {
            this.gcashNumber = gcashNumber;
            this.gcashName = gcashName;
            this.amount = amount;
            this.bookingId = bookingId;
            this.qrCodeUrl = qrCodeUrl;
            this.expiryMinutes = expiryMinutes;
            this.referenceNumber = referenceNumber;
        }

        public String getGcashNumber() {
            return gcashNumber;
        }

        public String getGcashName() {
            return gcashName;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public Long getBookingId() {
            return bookingId;
        }

        public String getQrCodeUrl() {
            return qrCodeUrl;
        }

        public long getExpiryMinutes() {
            return expiryMinutes;
        }

        public String getReferenceNumber() {
            return referenceNumber;
        }
    }

    public GcashPaymentInstructions getGcashPaymentInstructions(Long bookingId) {
        Optional<Booking> bookingOpt = bookingRepository.findById(bookingId);
        if (bookingOpt.isEmpty()) {
            throw new RuntimeException("Booking not found: " + bookingId);
        }
        Booking booking = bookingOpt.get();
        return new GcashPaymentInstructions(
                "09171234567",
                "HomeFindr",
                booking.getTotalPrice(),
                bookingId,
                null,
                booking.getPaymentExpiryMinutes(),
                booking.getPaymentReference());
    }

    @Transactional
    public Booking verifyGcashPayment(Long bookingId, String referenceNumber) {
        Optional<Booking> bookingOpt = bookingRepository.findById(bookingId);
        if (bookingOpt.isEmpty()) {
            throw new RuntimeException("Booking not found: " + bookingId);
        }
        Booking booking = bookingOpt.get();

        if (booking.isPaid()) {
            logger.info("⚠️ Booking {} is already paid, returning existing booking", bookingId);
            return booking;
        }

        if (booking.isPaymentExpired()) {
            throw new RuntimeException("Payment time has expired. Please create a new booking.");
        }

        // ✅ FIXED: Let markAsPaid() handle ALL amount calculations
        booking.markAsPaid();
        booking.setPaymentStatus(Booking.PaymentStatus.PAID);
        booking.setPaidAt(LocalDateTime.now());

        // Auto-confirm the booking based on property type
        if (booking.getProperty().isBoardingHouseType()) {
            booking.setStatus(Booking.BookingStatus.RESERVED);
        } else {
            booking.setStatus(Booking.BookingStatus.CONFIRMED);
        }

        if (referenceNumber != null && !referenceNumber.trim().isEmpty()) {
            booking.setPaymentReference(referenceNumber.trim());
        }

        Booking savedBooking = bookingRepository.save(booking);

        // ✅ FIXED: Process payment to admin wallet AFTER booking is properly set up
        logger.info("💰 Processing payment to admin wallet for booking: {}", bookingId);
        processPaymentToAdminWallet(savedBooking);

        // ✅ DEBUG: Check owner wallet balance after payment
        try {
            var owner = userService.getUserById(savedBooking.getProperty().getOwner().getId()).orElse(null);
            if (owner != null) {
                BigDecimal ownerBalance = walletService.getWalletBalance(owner.getId());
                logger.info("🔍 DEBUG OWNER BALANCE - Owner {} balance after payment: ₱{}",
                        owner.getEmail(), ownerBalance);
            }
        } catch (Exception e) {
            logger.error("❌ Error checking owner balance: {}", e.getMessage());
        }

        // ✅ FIXED: Create admin earnings record for ALL payments
        try {
            adminEarningsService.createEarningsRecord(savedBooking);
            logger.info("💰 Created admin earnings record for booking: {} - Commission: ₱{}, Owner Payout Due: ₱{}",
                    bookingId, savedBooking.getCommissionAmount(), savedBooking.getOwnerEarnings());
        } catch (Exception e) {
            logger.error("❌ Error creating admin earnings record: {}", e.getMessage());
            // Don't fail the payment if earnings recording fails
        }

        logger.info("✅ GCash payment verified for booking: {}", bookingId);
        return savedBooking;
    }

    // ✅ FIXED: Process payment to admin wallet ONLY - NO owner payments here
    private void processPaymentToAdminWallet(Booking booking) {
        try {
            // Get admin user
            var admin = userService.findAdminUser();

            if (admin != null) {
                BigDecimal amountToAdmin = booking.getAmountPaid(); // ✅ CORRECT!

                // ✅ FIXED: ALWAYS process payment to admin - NO duplicate check
                logger.info("💰 Processing payment of ₱{} to admin wallet for booking {}",
                        amountToAdmin, booking.getId());

                // ✅ FIXED: Use addToWallet method to add payment to admin wallet ONLY
                walletService.addToWallet(admin.getId(), amountToAdmin,
                        "Payment for booking #" + booking.getId() + " - " +
                                (booking.isBoardingHouseReservation() ? "Reservation Fee" : "Hotel Booking"));

                logger.info("✅ Payment of ₱{} successfully added to admin wallet for booking {}",
                        amountToAdmin, booking.getId());
            } else {
                logger.error("❌ Admin user not found - cannot process payment to admin wallet");
                throw new RuntimeException("Admin user not found - payment processing failed");
            }
        } catch (Exception e) {
            logger.error("❌ Error processing payment to admin wallet: {}", e.getMessage());
            throw new RuntimeException("Failed to process payment to admin: " + e.getMessage());
        }
    }

    public void processGcashPayment(Long bookingId) {
        Optional<Booking> bookingOpt = bookingRepository.findById(bookingId);
        if (bookingOpt.isEmpty()) {
            throw new RuntimeException("Booking not found: " + bookingId);
        }
        Booking booking = bookingOpt.get();
        booking.markAsAwaitingPayment();
        bookingRepository.save(booking);
        logger.info("✅ GCash payment initiated for booking: {}", bookingId);
    }

    public Booking.PaymentStatus checkPaymentStatus(Long bookingId) {
        Optional<Booking> bookingOpt = bookingRepository.findById(bookingId);
        if (bookingOpt.isEmpty()) {
            throw new RuntimeException("Booking not found: " + bookingId);
        }
        return bookingOpt.get().getPaymentStatus();
    }

    // ✅ FIXED: Process manual payment with admin wallet integration ONLY
    @Transactional
    public Booking processManualPayment(Long bookingId, BigDecimal amount, String paymentMethod) {
        Optional<Booking> bookingOpt = bookingRepository.findById(bookingId);
        if (bookingOpt.isEmpty()) {
            throw new RuntimeException("Booking not found: " + bookingId);
        }
        Booking booking = bookingOpt.get();

        // ✅ FIXED: Let markAsPaid() handle ALL amount calculations
        booking.markAsPaid();
        booking.setPaymentStatus(Booking.PaymentStatus.PAID);
        booking.setPaidAt(java.time.LocalDateTime.now());

        // Set payment method
        if ("GCASH".equalsIgnoreCase(paymentMethod)) {
            booking.setPaymentMethod(Booking.PaymentMethod.GCASH);
        } else if ("PAYMAYA".equalsIgnoreCase(paymentMethod)) {
            booking.setPaymentMethod(Booking.PaymentMethod.PAYMAYA);
        } else if ("BANK_TRANSFER".equalsIgnoreCase(paymentMethod)) {
            booking.setPaymentMethod(Booking.PaymentMethod.BANK_TRANSFER);
        }

        // Auto-confirm if fully paid
        if (amount.compareTo(booking.getTotalPrice()) >= 0) {
            if (booking.getProperty().isBoardingHouseType()) {
                booking.setStatus(Booking.BookingStatus.RESERVED);
            } else {
                booking.setStatus(Booking.BookingStatus.CONFIRMED);
            }
        }

        Booking paidBooking = bookingRepository.save(booking);

        // ✅ FIXED: Process payment to admin wallet AFTER booking is saved
        logger.info("💰 Processing manual payment to admin wallet for booking: {}", bookingId);
        processPaymentToAdminWallet(paidBooking);

        // Create admin earnings record
        try {
            adminEarningsService.createEarningsRecord(paidBooking);
            logger.info("💰 Created admin earnings record for manual payment: {}", bookingId);
        } catch (Exception e) {
            logger.error("❌ Error creating admin earnings record for manual payment: {}", e.getMessage());
        }

        logger.info("✅ Manual payment processed for booking {}: ₱{} via {}", bookingId, amount, paymentMethod);
        return paidBooking;
    }

    // ✅ NEW: Check if payment was already processed to admin
    public boolean isPaymentProcessedToAdmin(Booking booking) {
        try {
            var admin = userService.findAdminUser();
            if (admin != null) {
                // Check if there's a recent transaction for this booking to admin
                // This is a simplified check - you might want to implement a more robust check
                Wallet adminWallet = walletService.getWalletByUserId(admin.getId());
                // For now, we'll assume payment needs to be processed
                return false;
            }
            return false;
        } catch (Exception e) {
            logger.error("❌ Error checking if payment was processed to admin: {}", e.getMessage());
            return false;
        }
    }
}