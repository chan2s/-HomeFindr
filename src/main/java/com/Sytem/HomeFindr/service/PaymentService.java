package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Booking;
import com.Sytem.HomeFindr.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
            return booking;
        }

        if (booking.isPaymentExpired()) {
            throw new RuntimeException("Payment time has expired. Please create a new booking.");
        }

        // ✅ FIXED: Mark as paid first (this calculates commission and owner earnings)
        booking.markAsPaid();

        // Set payment status and update booking
        booking.setPaymentStatus(Booking.PaymentStatus.PAID);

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

        // ✅ FIXED: Process payment to admin wallet using correct method
        processPaymentToAdminWallet(savedBooking);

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

    // ✅ FIXED: Process payment to admin wallet using correct method
    private void processPaymentToAdminWallet(Booking booking) {
        try {
            // Get admin user
            var admin = userService.findAdminUser();

            if (admin != null) {
                BigDecimal amountToAdmin = booking.getAmountPaid();

                // ✅ FIXED: Use addToWallet method instead of undefined method
                walletService.addToWallet(admin.getId(), amountToAdmin,
                        "Payment for booking #" + booking.getId() + " - " +
                                (booking.isBoardingHouseReservation() ? "Reservation Fee" : "Hotel Booking"));

                logger.info("💰 Payment of ₱{} added to admin wallet for booking {}", amountToAdmin, booking.getId());
            } else {
                logger.warn("⚠️ Admin user not found - payment not added to wallet");
            }
        } catch (Exception e) {
            logger.error("❌ Error processing payment to admin wallet: {}", e.getMessage());
            // Don't fail the payment if wallet processing fails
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

    // ✅ FIXED: Process manual payment with admin wallet integration
    @Transactional
    public Booking processManualPayment(Long bookingId, BigDecimal amount, String paymentMethod) {
        Optional<Booking> bookingOpt = bookingRepository.findById(bookingId);
        if (bookingOpt.isEmpty()) {
            throw new RuntimeException("Booking not found: " + bookingId);
        }
        Booking booking = bookingOpt.get();

        booking.setAmountPaid(amount);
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

        // Calculate commission and owner earnings
        booking.setCommissionAmount(booking.calculateCommission());
        booking.setOwnerEarnings(booking.calculateOwnerEarnings());

        // Auto-confirm if fully paid
        if (amount.compareTo(booking.getTotalPrice()) >= 0) {
            if (booking.getProperty().isBoardingHouseType()) {
                booking.setStatus(Booking.BookingStatus.RESERVED);
            } else {
                booking.setStatus(Booking.BookingStatus.CONFIRMED);
            }
        }

        Booking paidBooking = bookingRepository.save(booking);

        // ✅ FIXED: Process payment to admin wallet for manual payments too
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
}