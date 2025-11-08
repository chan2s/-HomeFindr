package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    List<Promotion> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);

    List<Promotion> findByPropertyIdAndIsActiveTrueOrderByCreatedAtDesc(Long propertyId);

    @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true " +
            "AND :today BETWEEN p.startDate AND p.endDate " +
            "AND (p.usageLimit IS NULL OR p.currentUsage < p.usageLimit)")
    List<Promotion> findActivePromotionsForProperty(@Param("propertyId") Long propertyId,
            @Param("today") LocalDate today);

    @Query("SELECT COUNT(p) > 0 FROM Promotion p WHERE p.property.id = :propertyId " +
            "AND p.isActive = true AND :today BETWEEN p.startDate AND p.endDate")
    boolean hasActivePromotions(@Param("propertyId") Long propertyId, @Param("today") LocalDate today);
}