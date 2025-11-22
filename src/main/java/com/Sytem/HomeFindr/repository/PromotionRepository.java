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

        // Find active promotions for a property
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate <= :today AND p.endDate >= :today")
        List<Promotion> findActivePromotionsByProperty(@Param("propertyId") Long propertyId,
                        @Param("today") LocalDate today);

        // Find all promotions for a property
        List<Promotion> findByPropertyId(Long propertyId);

        // Find currently active promotions
        @Query("SELECT p FROM Promotion p WHERE p.isActive = true AND p.startDate <= CURRENT_DATE AND p.endDate >= CURRENT_DATE")
        List<Promotion> findCurrentlyActivePromotions();

        // Find promotions by property type
        List<Promotion> findByPropertyType(Promotion.PropertyType propertyType);

        // Find promotions that are about to expire (within 7 days)
        @Query("SELECT p FROM Promotion p WHERE p.endDate BETWEEN :today AND :nextWeek AND p.isActive = true")
        List<Promotion> findExpiringPromotions(@Param("today") LocalDate today, @Param("nextWeek") LocalDate nextWeek);

        // Find active promotions for property (alternative method name)
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate <= CURRENT_DATE AND p.endDate >= CURRENT_DATE")
        List<Promotion> findActivePromotionsForProperty(@Param("propertyId") Long propertyId);

        // Find promotions by property ID ordered by creation date
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId ORDER BY p.createdAt DESC")
        List<Promotion> findByPropertyIdOrderByCreatedAtDesc(@Param("propertyId") Long propertyId);

        // Find active promotions by property ID ordered by creation date
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true ORDER BY p.createdAt DESC")
        List<Promotion> findByPropertyIdAndIsActiveTrueOrderByCreatedAtDesc(@Param("propertyId") Long propertyId);

        // Find promotions by property ID and active status
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true")
        List<Promotion> findByPropertyIdAndIsActiveTrue(@Param("propertyId") Long propertyId);

        // Find promotions that are active and valid for a specific date
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate <= :date AND p.endDate >= :date")
        List<Promotion> findActivePromotionsByPropertyAndDate(@Param("propertyId") Long propertyId,
                        @Param("date") LocalDate date);

        // Count active promotions for a property
        @Query("SELECT COUNT(p) FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate <= CURRENT_DATE AND p.endDate >= CURRENT_DATE")
        Long countActivePromotionsByProperty(@Param("propertyId") Long propertyId);

        // Find promotions that will start in the future
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate > CURRENT_DATE")
        List<Promotion> findUpcomingPromotionsByProperty(@Param("propertyId") Long propertyId);

        // Find expired promotions for a property
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.endDate < CURRENT_DATE")
        List<Promotion> findExpiredPromotionsByProperty(@Param("propertyId") Long propertyId);

        // Find active promotions for property with date parameter (overloaded method)
        @Query("SELECT p FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate <= :date AND p.endDate >= :date")
        List<Promotion> findActivePromotionsForProperty(@Param("propertyId") Long propertyId,
                        @Param("date") LocalDate date);

        // ✅ NEW: Check if property has active promotions for a specific date
        @Query("SELECT COUNT(p) > 0 FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate <= :date AND p.endDate >= :date")
        Boolean hasActivePromotions(@Param("propertyId") Long propertyId, @Param("date") LocalDate date);

        // ✅ NEW: Check if property has any active promotions (using current date)
        @Query("SELECT COUNT(p) > 0 FROM Promotion p WHERE p.property.id = :propertyId AND p.isActive = true AND p.startDate <= CURRENT_DATE AND p.endDate >= CURRENT_DATE")
        Boolean hasActivePromotions(@Param("propertyId") Long propertyId);

}