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

    // ✅ ADD THIS MISSING METHOD
    public List<Promotion> findActivePromotionsByPropertyId(Long propertyId) {
        try {
            List<Promotion> promotions = promotionRepository.findByPropertyIdAndIsActiveTrue(propertyId);
            logger.info("📊 Loaded {} active promotions for property {} using findActivePromotionsByPropertyId",
                    promotions.size(), propertyId);
            return promotions;
        } catch (Exception e) {
            logger.error("❌ Error getting active promotions for property {}: {}", propertyId, e.getMessage());
            return List.of();
        }
    }

    // ✅ NEW: Determine property type based on property characteristics
    public Promotion.PropertyType determinePropertyType(Property property) {
        // Simple heuristic: if property has "boarding" in title or description, or has
        // multiple rooms for long-term
        if (property.getTitle().toLowerCase().contains("boarding") ||
                property.getTitle().toLowerCase().contains("bh") ||
                property.getDescription().toLowerCase().contains("boarding") ||
                property.getDescription().toLowerCase().contains("monthly") ||
                property.getDescription().toLowerCase().contains("long term")) {
            return Promotion.PropertyType.BOARDING_HOUSE;
        }
        return Promotion.PropertyType.HOTEL;
    }

    // ✅ NEW: Check if property has any active promotion
    public boolean hasActivePromotion(Long propertyId) {
        try {
            LocalDate today = LocalDate.now();
            List<Promotion> activePromotions = promotionRepository.findActivePromotionsForProperty(propertyId, today);
            boolean hasActive = !activePromotions.isEmpty();
            logger.info("🔍 Property {} has active promotion: {}", propertyId, hasActive);
            return hasActive;
        } catch (Exception e) {
            logger.error("❌ Error checking active promotion for property {}: {}", propertyId, e.getMessage());
            return false;
        }
    }

    // ✅ NEW: Get currently active promotion for property
    public Optional<Promotion> getActivePromotion(Long propertyId) {
        try {
            LocalDate today = LocalDate.now();
            List<Promotion> activePromotions = promotionRepository.findActivePromotionsForProperty(propertyId, today);
            if (!activePromotions.isEmpty()) {
                return Optional.of(activePromotions.get(0));
            }
            return Optional.empty();
        } catch (Exception e) {
            logger.error("❌ Error getting active promotion for property {}: {}", propertyId, e.getMessage());
            return Optional.empty();
        }
    }

    // ✅ NEW: Deactivate all promotions for a property
    public void deactivateAllPromotions(Long propertyId) {
        try {
            List<Promotion> activePromotions = promotionRepository
                    .findByPropertyIdAndIsActiveTrueOrderByCreatedAtDesc(propertyId);
            for (Promotion promo : activePromotions) {
                promo.setIsActive(false);
                logger.info("🔴 Deactivated promotion: {} (ID: {})", promo.getTitle(), promo.getId());
            }
            promotionRepository.saveAll(activePromotions);
            logger.info("✅ Deactivated all {} promotions for property {}", activePromotions.size(), propertyId);
        } catch (Exception e) {
            logger.error("❌ Error deactivating all promotions for property {}: {}", propertyId, e.getMessage());
        }
    }

    // ✅ UPDATED: Create promotion with validation and property type detection
    public Promotion createPromotion(Promotion promotion) {
        Long propertyId = promotion.getProperty().getId();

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

        // ✅ NEW: Validate BH-specific fields
        if (promotion.getPropertyType() == Promotion.PropertyType.BOARDING_HOUSE) {
            if (promotion.getPromoType() == Promotion.PromoType.LONG_STAY && promotion.getMinStayMonths() == null) {
                throw new RuntimeException("Minimum stay months is required for Long-Stay promotions");
            }
            if (promotion.getPromoType() == Promotion.PromoType.GROUP_BOOKING && promotion.getGroupSize() == null) {
                throw new RuntimeException("Group size is required for Group Booking promotions");
            }
        }

        // ✅ NEW: Check if property already has an active promotion
        if (promotion.getIsActive() && hasActivePromotion(propertyId)) {
            Optional<Promotion> activePromo = getActivePromotion(propertyId);
            String activePromoName = activePromo.map(Promotion::getTitle).orElse("Unknown");
            throw new RuntimeException("Property already has an active promotion: '" + activePromoName
                    + "'. Please deactivate it first before creating a new active promotion.");
        }

        // Set default values
        if (promotion.getIsActive() == null) {
            promotion.setIsActive(true);
        }
        if (promotion.getCurrentUsage() == null) {
            promotion.setCurrentUsage(0);
        }

        // ✅ NEW: Auto-detect property type if not set
        if (promotion.getPropertyType() == null) {
            promotion.setPropertyType(determinePropertyType(promotion.getProperty()));
        }

        Promotion savedPromotion = promotionRepository.save(promotion);
        logger.info("✅ Created {} promotion: {} ({}% off) for property {}",
                savedPromotion.getPropertyType().getDisplayName(),
                savedPromotion.getTitle(), savedPromotion.getDiscountPercentage(),
                savedPromotion.getProperty().getId());
        return savedPromotion;
    }

    // ✅ UPDATED: Update promotion with single active promotion validation
    public Promotion updatePromotion(Long promotionId, Promotion promotionDetails) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new RuntimeException("Promotion not found"));

        Long propertyId = promotion.getProperty().getId();

        // ✅ NEW: Check if activating this promotion would conflict with existing active
        // promotion
        if (promotionDetails.getIsActive() && !promotion.getIsActive()) {
            Optional<Promotion> activePromo = getActivePromotion(propertyId);
            if (activePromo.isPresent() && !activePromo.get().getId().equals(promotionId)) {
                String activePromoName = activePromo.get().getTitle();
                throw new RuntimeException("Cannot activate this promotion. Property already has an active promotion: '"
                        + activePromoName + "'. Please deactivate it first.");
            }
        }

        promotion.setTitle(promotionDetails.getTitle());
        promotion.setDescription(promotionDetails.getDescription());
        promotion.setPromoType(promotionDetails.getPromoType());
        promotion.setDiscountPercentage(promotionDetails.getDiscountPercentage());
        promotion.setStartDate(promotionDetails.getStartDate());
        promotion.setEndDate(promotionDetails.getEndDate());
        promotion.setUsageLimit(promotionDetails.getUsageLimit());
        promotion.setIsActive(promotionDetails.getIsActive());

        // ✅ NEW: Update BH-specific fields
        if (promotion.getPropertyType() == Promotion.PropertyType.BOARDING_HOUSE) {
            promotion.setDurationMonths(promotionDetails.getDurationMonths());
            promotion.setMinStayMonths(promotionDetails.getMinStayMonths());
            promotion.setGroupSize(promotionDetails.getGroupSize());
        }

        Promotion updatedPromotion = promotionRepository.save(promotion);
        logger.info("✅ Updated promotion: {} (ID: {})", updatedPromotion.getTitle(), promotionId);
        return updatedPromotion;
    }

    // ✅ UPDATED: Activate promotion with single active promotion validation
    public Promotion activatePromotion(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new RuntimeException("Promotion not found"));

        Long propertyId = promotion.getProperty().getId();

        // ✅ NEW: Check if property already has an active promotion
        Optional<Promotion> activePromo = getActivePromotion(propertyId);
        if (activePromo.isPresent() && !activePromo.get().getId().equals(promotionId)) {
            String activePromoName = activePromo.get().getTitle();
            throw new RuntimeException("Cannot activate promotion. Property already has an active promotion: '"
                    + activePromoName + "'. Please deactivate it first.");
        }

        promotion.setIsActive(true);
        Promotion activatedPromotion = promotionRepository.save(promotion);
        logger.info("🟢 Activated promotion: {} (ID: {})", activatedPromotion.getTitle(), promotionId);
        return activatedPromotion;
    }

    // Keep all your existing methods below (they remain the same)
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

    // Debug method to check promotion data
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

    // Validate if promotion can be applied to booking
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