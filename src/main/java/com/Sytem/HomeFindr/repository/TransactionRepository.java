package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    List<Transaction> findByWalletIdOrderByCreatedAtDesc(Long walletId);

    List<Transaction> findByBookingIdOrderByCreatedAtDesc(Long bookingId);

    List<Transaction> findByTypeOrderByCreatedAtDesc(Transaction.TransactionType type);
}