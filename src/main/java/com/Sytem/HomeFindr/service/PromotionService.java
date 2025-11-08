package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Promotion;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.repository.PromotionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class PromotionService {

    private static final Logger logger = LoggerFactory.getLogger(PromotionService.class);

    @Autowired
    private PromotionRepository promotionRepository;

    @Autowired
    private PropertyService propertyService;

    public Promotion createPromotion(Promotion promotion) {
        // Validate dates
        if (promotion.getStartDate().isAfter(promotion.getEndDate())) {
            throw new RuntimeException("Start date cannot be after end date");
        }

        if (promotion.getStartDate().isBefore(LocalDate.now())) {
            throw new RuntimeException("Start date cannot be in the past");
        }

        // Validate discount percentage
        if (promotion.getDiscountPercentage() <= 0 || promotion.getDiscountPercentage() > 100) {
            throw new RuntimeException("Discount percentage must be between 1 and 100");
        }

        // Set default values
        promotion.setIsActive(true);
        promotion.setCurrentUsage(0);

        Promotion savedPromotion = promotionRepository.save(promotion);
        logger.info("✅ Created promotion: {} ({}% off) for property {}",
                savedPromotion.getTitle(), savedPromotion.getDiscountPercentage(),
                savedPromotion.getProperty().getId());
        return savedPromotion;
    }

    public List<Promotion> getPromotionsByProperty(Long propertyId) {
        try {
            List<Promotion> promotions = promotionRepository.findByPropertyIdOrderByCreatedAtDesc(propertyId);
            logger.info("📊 Loaded {} total promotions for property {}", promotions.size(), propertyId);
            return promotions;
        } catch (Exception e) {
            logger.error("❌ Error getting promotions for property {}: {}", propertyId, e.getMessage());
            return List.of();
        }
    }

    public List<Promotion> getActivePromotionsByProperty(Long propertyId) {
        try {
            List<Promotion> promotions = promotionRepository
                    .findByPropertyIdAndIsActiveTrueOrderByCreatedAtDesc(propertyId);
            logger.info("📊 Loaded {} active promotions for property {}", promotions.size(), propertyId);
            return promotions;
        } catch (Exception e) {
            logger.error("❌ Error getting active promotions for property {}: {}", propertyId, e.getMessage());
            return List.of();
        }
    }

    public List<Promotion> getCurrentlyActivePromotions(Long propertyId) {
        try {
            LocalDate today = LocalDate.now();
            logger.info("🔍 Fetching currently active promotions for property {} on date {}", propertyId, today);

            List<Promotion> promotions = promotionRepository.findActivePromotionsForProperty(propertyId, today);

            logger.info("✅ Found {} currently active promotions for property {}", promotions.size(), propertyId);

            // Enhanced debugging
            for (Promotion promo : promotions) {
                boolean isCurrentlyActive = promo.isCurrentlyActive();
                logger.info("   🎯 Promotion {}: {} ({}% off) - {} to {} - Currently Active: {}",
                        promo.getId(), promo.getTitle(), promo.getDiscountPercentage(),
                        promo.getStartDate(), promo.getEndDate(), isCurrentlyActive);
            }

            return promotions;
        } catch (Exception e) {
            logger.error("❌ Error getting currently active promotions for property {}: {}", propertyId, e.getMessage());
            return List.of();
        }
    }

    public Optional<Promotion> getPromotionById(Long promotionId) {
        try {
            Optional<Promotion> promotion = promotionRepository.findById(promotionId);
            if (promotion.isPresent()) {
                logger.info("📊 Loaded promotion: {} (ID: {})", promotion.get().getTitle(), promotionId);
            } else {
                logger.warn("⚠️ Promotion not found with ID: {}", promotionId);
            }
            return promotion;
        } catch (Exception e) {
            logger.error("❌ Error getting promotion by ID {}: {}", promotionId, e.getMessage());
            return Optional.empty();
        }
    }

    public Promotion updatePromotion(Long promotionId, Promotion promotionDetails) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new RuntimeException("Promotion not found"));

        // Validate the promotion belongs to the owner's property
        // This check should be done in controller

        promotion.setTitle(promotionDetails.getTitle());
        promotion.setDescription(promotionDetails.getDescription());
        promotion.setPromoType(promotionDetails.getPromoType());
        promotion.setDiscountPercentage(promotionDetails.getDiscountPercentage());
        promotion.setStartDate(promotionDetails.getStartDate());
        promotion.setEndDate(promotionDetails.getEndDate());
        promotion.setUsageLimit(promotionDetails.getUsageLimit());
        promotion.setIsActive(promotionDetails.getIsActive());

        Promotion updatedPromotion = promotionRepository.save(promotion);
        logger.info("✅ Updated promotion: {} (ID: {})", updatedPromotion.getTitle(), promotionId);
        return updatedPromotion;
    }

    public void deletePromotion(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new RuntimeException("Promotion not found"));
        promotionRepository.delete(promotion);
        logger.info("🗑️ Deleted promotion: {} (ID: {})", promotion.getTitle(), promotionId);
    }

    public Promotion deactivatePromotion(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new RuntimeException("Promotion not found"));
        promotion.setIsActive(false);
        Promotion deactivatedPromotion = promotionRepository.save(promotion);
        logger.info("🔴 Deactivated promotion: {} (ID: {})", deactivatedPromotion.getTitle(), promotionId);
        return deactivatedPromotion;
    }

    public Promotion activatePromotion(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new RuntimeException("Promotion not found"));
        promotion.setIsActive(true);
        Promotion activatedPromotion = promotionRepository.save(promotion);
        logger.info("🟢 Activated promotion: {} (ID: {})", activatedPromotion.getTitle(), promotionId);
        return activatedPromotion;
    }

    public Promotion incrementUsage(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new RuntimeException("Promotion not found"));

        if (promotion.getUsageLimit() != null &&
                promotion.getCurrentUsage() >= promotion.getUsageLimit()) {
            throw new RuntimeException("Promotion usage limit reached");
        }

        promotion.setCurrentUsage(promotion.getCurrentUsage() + 1);
        Promotion updatedPromotion = promotionRepository.save(promotion);
        logger.info("📈 Incremented usage for promotion: {} (ID: {}) - Usage: {}/{}",
                updatedPromotion.getTitle(), promotionId,
                updatedPromotion.getCurrentUsage(), updatedPromotion.getUsageLimit());
        return updatedPromotion;
    }

    public boolean hasActivePromotions(Long propertyId) {
        try {
            LocalDate today = LocalDate.now();
            boolean hasPromos = promotionRepository.hasActivePromotions(propertyId, today);
            logger.info("🔍 Check active promotions for property {}: {}", propertyId, hasPromos);
            return hasPromos;
        } catch (Exception e) {
            logger.error("❌ Error checking active promotions for property {}: {}", propertyId, e.getMessage());
            return false;
        }
    }

    // Get promotions overview for owner dashboard
    public Map<String, Object> getPromotionsOverview(Long ownerId) {
        Map<String, Object> overview = new HashMap<>();
        try {
            List<Property> properties = propertyService.getPropertiesByOwner(ownerId);

            int totalPromotions = 0;
            int activePromotions = 0;
            int expiredPromotions = 0;
            int upcomingPromotions = 0;

            for (Property property : properties) {
                List<Promotion> propertyPromotions = getPromotionsByProperty(property.getId());
                totalPromotions += propertyPromotions.size();

                for (Promotion promo : propertyPromotions) {
                    if (promo.isCurrentlyActive()) {
                        activePromotions++;
                    } else if (promo.getEndDate().isBefore(LocalDate.now())) {
                        expiredPromotions++;
                    } else if (promo.getStartDate().isAfter(LocalDate.now())) {
                        upcomingPromotions++;
                    }
                }
            }

            overview.put("totalPromotions", totalPromotions);
            overview.put("activePromotions", activePromotions);
            overview.put("expiredPromotions", expiredPromotions);
            overview.put("upcomingPromotions", upcomingPromotions);
            overview.put("propertiesWithPromotions", properties.size());

            logger.info("📊 Promotions overview for owner {}: {} total, {} active, {} expired, {} upcoming",
                    ownerId, totalPromotions, activePromotions, expiredPromotions, upcomingPromotions);

        } catch (Exception e) {
            logger.error("❌ Error getting promotions overview for owner {}: {}", ownerId, e.getMessage());
            overview.put("error", e.getMessage());
        }
        return overview;
    }

    // ✅ NEW: Debug method to check promotion data
    public Map<String, Object> debugPromotionData(Long propertyId) {
        Map<String, Object> debugInfo = new HashMap<>();
        try {
            LocalDate today = LocalDate.now();

            List<Promotion> allPromotions = promotionRepository.findByPropertyIdOrderByCreatedAtDesc(propertyId);
            List<Promotion> activePromotions = promotionRepository
                    .findByPropertyIdAndIsActiveTrueOrderByCreatedAtDesc(propertyId);
            List<Promotion> currentlyActive = promotionRepository.findActivePromotionsForProperty(propertyId, today);

            debugInfo.put("propertyId", propertyId);
            debugInfo.put("today", today);
            debugInfo.put("totalPromotions", allPromotions.size());
            debugInfo.put("activePromotions", activePromotions.size());
            debugInfo.put("currentlyActivePromotions", currentlyActive.size());
            debugInfo.put("allPromotions", allPromotions);
            debugInfo.put("hasActivePromotions", promotionRepository.hasActivePromotions(propertyId, today));

            logger.info("🔍 Promotion Debug Data for property {}:", propertyId);
            logger.info("   Total Promotions: {}", allPromotions.size());
            logger.info("   Active Promotions: {}", activePromotions.size());
            logger.info("   Currently Active: {}", currentlyActive.size());
            logger.info("   Has Active Promotions: {}", debugInfo.get("hasActivePromotions"));

        } catch (Exception e) {
            debugInfo.put("error", e.getMessage());
            logger.error("❌ Error in promotion debug: {}", e.getMessage());
        }
        return debugInfo;
    }

    // ✅ NEW: Validate if promotion can be applied to booking
    public boolean validatePromotionForBooking(Long promotionId, LocalDate checkInDate, LocalDate checkOutDate) {
        try {
            Optional<Promotion> promotionOpt = getPromotionById(promotionId);
            if (promotionOpt.isEmpty()) {
                return false;
            }

            Promotion promotion = promotionOpt.get();

            // Check if promotion is active
            if (!promotion.getIsActive()) {
                logger.warn("Promotion {} is not active", promotionId);
                return false;
            }

            // Check if current date is within promotion period
            LocalDate today = LocalDate.now();
            if (today.isBefore(promotion.getStartDate()) || today.isAfter(promotion.getEndDate())) {
                logger.warn("Promotion {} is not valid today", promotionId);
                return false;
            }

            // Check if booking dates overlap with promotion period
            boolean datesOverlap = !checkOutDate.isBefore(promotion.getStartDate()) &&
                    !checkInDate.isAfter(promotion.getEndDate());

            if (!datesOverlap) {
                logger.warn("Booking dates don't overlap with promotion period");
                return false;
            }

            // Check usage limit
            if (promotion.getUsageLimit() != null &&
                    promotion.getCurrentUsage() >= promotion.getUsageLimit()) {
                logger.warn("Promotion {} usage limit reached", promotionId);
                return false;
            }

            logger.info("✅ Promotion {} validated successfully for booking", promotionId);
            return true;

        } catch (Exception e) {
            logger.error("❌ Error validating promotion {} for booking: {}", promotionId, e.getMessage());
            return false;
        }
    }
}