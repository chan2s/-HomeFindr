package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.AdminEarnings;
import com.Sytem.HomeFindr.entity.Property;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AdminEarningsRepository extends JpaRepository<AdminEarnings, Long> {

        List<AdminEarnings> findByBookingId(Long bookingId);

        List<AdminEarnings> findByOwnerId(Long ownerId);

        List<AdminEarnings> findByPayoutStatus(AdminEarnings.PayoutStatus payoutStatus);

        List<AdminEarnings> findByPropertyType(Property.PropertyType propertyType);

        List<AdminEarnings> findTop10ByOrderByTransactionDateDesc();

        default List<AdminEarnings> findTopByOrderByTransactionDateDesc(int limit) {
                return findTop10ByOrderByTransactionDateDesc().stream().limit(limit).toList();
        }

        @Query("SELECT SUM(ae.commissionAmount) FROM AdminEarnings ae")
        BigDecimal sumCommissionAmount();

        @Query("SELECT SUM(ae.commissionAmount) FROM AdminEarnings ae WHERE ae.propertyType IN :propertyTypes")
        BigDecimal sumCommissionByPropertyTypes(@Param("propertyTypes") List<Property.PropertyType> propertyTypes);

        @Query("SELECT SUM(ae.commissionAmount) FROM AdminEarnings ae WHERE ae.transactionDate >= :sinceDate")
        BigDecimal sumCommissionSinceDate(@Param("sinceDate") LocalDateTime sinceDate);

        @Query("SELECT SUM(ae.ownerPayout) FROM AdminEarnings ae WHERE ae.payoutStatus = com.Sytem.HomeFindr.entity.AdminEarnings.PayoutStatus.PENDING")
        BigDecimal sumPendingPayoutAmount();

        // ✅ FIXED: Added alias method for consistency with service layer
        default BigDecimal findPendingPayoutAmount() {
                return sumPendingPayoutAmount();
        }

        long countByPayoutStatus(AdminEarnings.PayoutStatus payoutStatus);

        List<AdminEarnings> findByTransactionDateBetween(LocalDateTime start, LocalDateTime end);

        // ✅ Custom queries for dashboard statistics
        @Query("SELECT SUM(ae.commissionAmount) FROM AdminEarnings ae WHERE ae.transactionDate BETWEEN :start AND :end")
        BigDecimal findTotalCommissionBetweenDates(@Param("start") LocalDateTime start,
                        @Param("end") LocalDateTime end);

        @Query("SELECT SUM(ae.commissionAmount) FROM AdminEarnings ae WHERE ae.payoutStatus = com.Sytem.HomeFindr.entity.AdminEarnings.PayoutStatus.PAID AND ae.transactionDate BETWEEN :start AND :end")
        BigDecimal findPaidCommissionBetweenDates(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

        @Query("SELECT SUM(ae.commissionAmount) FROM AdminEarnings ae WHERE ae.propertyType = :propertyType AND ae.transactionDate BETWEEN :start AND :end")
        BigDecimal findCommissionByPropertyTypeBetweenDates(@Param("propertyType") Property.PropertyType propertyType,
                        @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

        @Query("SELECT COUNT(ae) FROM AdminEarnings ae WHERE ae.payoutStatus = com.Sytem.HomeFindr.entity.AdminEarnings.PayoutStatus.PENDING")
        Long countPendingPayouts();

        @Query("SELECT ae FROM AdminEarnings ae WHERE ae.transactionDate BETWEEN :start AND :end ORDER BY ae.transactionDate DESC")
        List<AdminEarnings> findEarningsBetweenDates(@Param("start") LocalDateTime start,
                        @Param("end") LocalDateTime end);

        // ✅ NEW: For earnings graphs feature
        @Query("SELECT ae FROM AdminEarnings ae WHERE ae.ownerId = :ownerId AND ae.propertyId = :propertyId ORDER BY ae.transactionDate DESC")
        List<AdminEarnings> findByOwnerIdAndPropertyId(@Param("ownerId") Long ownerId,
                        @Param("propertyId") Long propertyId);
}