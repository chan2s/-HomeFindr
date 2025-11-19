package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    // Find transactions by wallet ID
    List<Transaction> findByWalletIdOrderByCreatedAtDesc(Long walletId);

    // Find transactions by type
    List<Transaction> findByTypeOrderByCreatedAtDesc(Transaction.TransactionType type);

    // Find transactions by status
    List<Transaction> findByStatusOrderByCreatedAtDesc(Transaction.TransactionStatus status);

    // Find transactions by type and status
    List<Transaction> findByTypeAndStatusOrderByCreatedAtDesc(Transaction.TransactionType type,
            Transaction.TransactionStatus status);

    // Find transactions within date range
    @Query("SELECT t FROM Transaction t WHERE t.createdAt BETWEEN :start AND :end ORDER BY t.createdAt DESC")
    List<Transaction> findByCreatedAtBetweenOrderByCreatedAtDesc(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    // Find transactions by type within date range
    @Query("SELECT t FROM Transaction t WHERE t.type = :type AND t.createdAt BETWEEN :start AND :end ORDER BY t.createdAt DESC")
    List<Transaction> findByTypeAndCreatedAtBetween(@Param("type") Transaction.TransactionType type,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    // Find transactions by status within date range
    @Query("SELECT t FROM Transaction t WHERE t.status = :status AND t.createdAt BETWEEN :start AND :end ORDER BY t.createdAt DESC")
    List<Transaction> findByStatusAndCreatedAtBetween(@Param("status") Transaction.TransactionStatus status,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    // Find transactions within date range (without ordering) - alias method
    default List<Transaction> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end) {
        return findByCreatedAtBetweenOrderByCreatedAtDesc(start, end);
    }

    // Find top N transactions ordered by creation date
    @Query("SELECT t FROM Transaction t ORDER BY t.createdAt DESC LIMIT :limit")
    List<Transaction> findTopByOrderByCreatedAtDesc(@Param("limit") int limit);

    // Find transactions by booking ID
    List<Transaction> findByBookingIdOrderByCreatedAtDesc(Long bookingId);

    // Find transactions by reference number
    Optional<Transaction> findByReferenceNumber(String referenceNumber);

    // Count transactions by type
    long countByType(Transaction.TransactionType type);

    // Count transactions by status
    long countByStatus(Transaction.TransactionStatus status);

    // Sum amount by type and date range
    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t WHERE t.type = :type AND t.createdAt BETWEEN :start AND :end")
    BigDecimal sumAmountByTypeAndDateRange(@Param("type") Transaction.TransactionType type,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}