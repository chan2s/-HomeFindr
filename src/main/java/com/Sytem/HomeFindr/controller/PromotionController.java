package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Promotion;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.PromotionService;
import com.Sytem.HomeFindr.service.PropertyService;
import com.Sytem.HomeFindr.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
@RequestMapping("/owner/promos")
public class PromotionController {

    private static final Logger logger = LoggerFactory.getLogger(PromotionController.class);

    @Autowired
    private PromotionService promotionService;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private UserService userService;

    // Main promotions overview page
    @GetMapping
    public String promotionsOverview(Principal principal, Model model) {
        try {
            logger.info("📊 Loading promotions overview");

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            // Get all properties owned by the user
            List<Property> properties = propertyService.getPropertiesByOwner(user.get().getId());
            logger.info("🏠 Found {} properties for user {}", properties.size(), user.get().getId());

            // Get promotions count for each property
            Map<Long, Long> promotionCounts = new HashMap<>();
            Map<Long, Long> activePromotionCounts = new HashMap<>();
            Map<Long, Boolean> hasActivePromotion = new HashMap<>();
            Map<Long, Promotion.PropertyType> propertyTypes = new HashMap<>();

            long totalPromotions = 0;
            long totalActivePromotions = 0;

            for (Property property : properties) {
                logger.info("🔍 Checking property: {} (ID: {})", property.getTitle(), property.getId());
                List<Promotion> promotions = promotionService.getPromotionsByProperty(property.getId());
                List<Promotion> activePromotions = promotionService.getCurrentlyActivePromotions(property.getId());

                long propPromoCount = promotions.size();
                long propActiveCount = activePromotions.size();

                promotionCounts.put(property.getId(), propPromoCount);
                activePromotionCounts.put(property.getId(), propActiveCount);
                hasActivePromotion.put(property.getId(), propActiveCount > 0);
                propertyTypes.put(property.getId(), promotionService.determinePropertyType(property));

                totalPromotions += propPromoCount;
                totalActivePromotions += propActiveCount;

                logger.info("🎯 Property {} has {} promotions ({} active)", property.getId(), propPromoCount,
                        propActiveCount);
            }

            model.addAttribute("user", user.get());
            model.addAttribute("properties", properties);
            model.addAttribute("promotionCounts", promotionCounts);
            model.addAttribute("activePromotionCounts", activePromotionCounts);
            model.addAttribute("hasActivePromotion", hasActivePromotion);
            model.addAttribute("propertyTypes", propertyTypes);
            model.addAttribute("totalPromotions", totalPromotions);
            model.addAttribute("totalActivePromotions", totalActivePromotions);
            model.addAttribute("today", LocalDate.now());

            logger.info("✅ Promotions overview loaded successfully");
            return "owner/promos/promotions-overview";

        } catch (Exception e) {
            logger.error("❌ ERROR in promotionsOverview: ", e);
            model.addAttribute("error", "Unable to load promotions overview");
            return "owner/promos/promotions-overview";
        }
    }

    // List promotions for a property
    @GetMapping("/{propertyId}/list")
    public String listPromotions(@PathVariable Long propertyId,
            Principal principal,
            Model model) {
        try {
            logger.info("📊 Loading promotions list for property ID: {}", propertyId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Property property = propertyService.getPropertyById(propertyId);
            if (property == null || !property.getOwner().getId().equals(user.get().getId())) {
                return "redirect:/owner/properties?error=access_denied";
            }

            List<Promotion> promotions = promotionService.getPromotionsByProperty(propertyId);
            List<Promotion> activePromotions = promotionService.getCurrentlyActivePromotions(propertyId);
            Optional<Promotion> currentActivePromo = promotionService.getActivePromotion(propertyId);
            Promotion.PropertyType propertyType = promotionService.determinePropertyType(property);

            model.addAttribute("property", property);
            model.addAttribute("promotions", promotions);
            model.addAttribute("activePromotions", activePromotions);
            model.addAttribute("currentActivePromo", currentActivePromo.orElse(null));
            model.addAttribute("propertyType", propertyType);
            model.addAttribute("user", user.get());
            model.addAttribute("today", LocalDate.now());

            logger.info("✅ Loaded {} promotions for property {}", promotions.size(), propertyId);

            return "owner/promos/promotions";
        } catch (Exception e) {
            logger.error("❌ Error loading promotions for property {}: {}", propertyId, e.getMessage());
            return "redirect:/owner/properties?error=promo_load_failed";
        }
    }

    // Show create promotion form
    @GetMapping("/{propertyId}/create")
    public String showCreateForm(@PathVariable Long propertyId,
            Principal principal,
            Model model) {
        try {
            logger.info("📝 Loading create promotion form for property ID: {}", propertyId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Property property = propertyService.getPropertyById(propertyId);
            if (property == null || !property.getOwner().getId().equals(user.get().getId())) {
                return "redirect:/owner/properties?error=access_denied";
            }

            // ✅ NEW: Determine property type
            Promotion.PropertyType propertyType = promotionService.determinePropertyType(property);
            List<Promotion.PromoType> availablePromoTypes = Promotion.getPromoTypesForProperty(propertyType);

            // ✅ NEW: Check if property already has active promotion
            boolean hasActivePromotion = promotionService.hasActivePromotion(propertyId);
            Optional<Promotion> activePromo = promotionService.getActivePromotion(propertyId);

            Promotion promotion = new Promotion();
            promotion.setProperty(property);
            promotion.setPropertyType(propertyType);
            promotion.setStartDate(LocalDate.now());
            promotion.setEndDate(LocalDate.now().plusDays(30));
            promotion.setIsActive(!hasActivePromotion);

            model.addAttribute("promotion", promotion);
            model.addAttribute("property", property);
            model.addAttribute("user", user.get());
            model.addAttribute("today", LocalDate.now());
            model.addAttribute("promoTypes", availablePromoTypes);
            model.addAttribute("propertyType", propertyType);
            model.addAttribute("hasActivePromotion", hasActivePromotion);
            model.addAttribute("activePromo", activePromo.orElse(null));

            logger.info("✅ Loaded create promotion form for property: {} ({})",
                    property.getTitle(), propertyType.getDisplayName());

            return "owner/promos/create-promotion";
        } catch (Exception e) {
            logger.error("❌ Error loading create promotion form for property {}: {}", propertyId, e.getMessage());
            return "redirect:/owner/properties?error=form_load_failed";
        }
    }

    // Create promotion
    @PostMapping("/{propertyId}/create")
    public String createPromotion(@PathVariable Long propertyId,
            @ModelAttribute Promotion promotion,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("🎯 Creating promotion for property ID: {}", propertyId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Property property = propertyService.getPropertyById(propertyId);
            if (property == null || !property.getOwner().getId().equals(user.get().getId())) {
                return "redirect:/owner/properties?error=access_denied";
            }

            promotion.setProperty(property);
            Promotion savedPromotion = promotionService.createPromotion(promotion);

            logger.info("✅ Successfully created promotion: {} for property {}",
                    savedPromotion.getTitle(), propertyId);

            String message = "Promotion '" + savedPromotion.getTitle() + "' created successfully!";
            if (!savedPromotion.getIsActive()) {
                message += " Note: Promotion was created as inactive because there's already an active promotion for this property.";
            }

            redirectAttributes.addFlashAttribute("success", message);
            return "redirect:/owner/promos/" + propertyId + "/list";

        } catch (Exception e) {
            logger.error("❌ Error creating promotion for property {}: {}", propertyId, e.getMessage());
            redirectAttributes.addFlashAttribute("error",
                    "Failed to create promotion: " + e.getMessage());
            return "redirect:/owner/promos/" + propertyId + "/create";
        }
    }

    // Edit promotion form
    @GetMapping("/edit/{promotionId}")
    public String showEditForm(@PathVariable Long promotionId,
            Principal principal,
            Model model) {
        try {
            logger.info("📝 Loading edit form for promotion ID: {}", promotionId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Optional<Promotion> promotionOpt = promotionService.getPromotionById(promotionId);
            if (promotionOpt.isEmpty()) {
                return "redirect:/owner/properties?error=promotion_not_found";
            }

            Promotion promotion = promotionOpt.get();
            Property property = promotion.getProperty();

            // Verify ownership
            if (!property.getOwner().getId().equals(user.get().getId())) {
                return "redirect:/owner/properties?error=access_denied";
            }

            // ✅ NEW: Get available promo types for this property type
            List<Promotion.PromoType> availablePromoTypes = Promotion
                    .getPromoTypesForProperty(promotion.getPropertyType());

            // ✅ NEW: Check if there's already an active promotion
            boolean hasActivePromotion = promotionService.hasActivePromotion(property.getId());
            Optional<Promotion> activePromo = promotionService.getActivePromotion(property.getId());

            model.addAttribute("promotion", promotion);
            model.addAttribute("property", property);
            model.addAttribute("user", user.get());
            model.addAttribute("today", LocalDate.now());
            model.addAttribute("promoTypes", availablePromoTypes);
            model.addAttribute("propertyType", promotion.getPropertyType());
            model.addAttribute("hasActivePromotion", hasActivePromotion);
            model.addAttribute("activePromo", activePromo.orElse(null));

            logger.info("✅ Loaded edit form for promotion: {}", promotion.getTitle());

            return "owner/promos/edit-promotion";
        } catch (Exception e) {
            logger.error("❌ Error loading edit form for promotion {}: {}", promotionId, e.getMessage());
            return "redirect:/owner/properties?error=edit_form_failed";
        }
    }

    // Update promotion
    @PostMapping("/update/{promotionId}")
    public String updatePromotion(@PathVariable Long promotionId,
            @ModelAttribute Promotion promotionDetails,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("🔄 Updating promotion ID: {}", promotionId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Promotion updatedPromotion = promotionService.updatePromotion(promotionId, promotionDetails);

            logger.info("✅ Successfully updated promotion: {} (ID: {})",
                    updatedPromotion.getTitle(), promotionId);

            redirectAttributes.addFlashAttribute("success",
                    "Promotion '" + updatedPromotion.getTitle() + "' updated successfully!");
            return "redirect:/owner/promos/" + updatedPromotion.getProperty().getId() + "/list";

        } catch (Exception e) {
            logger.error("❌ Error updating promotion {}: {}", promotionId, e.getMessage());
            redirectAttributes.addFlashAttribute("error",
                    "Failed to update promotion: " + e.getMessage());
            return "redirect:/owner/promos/edit/" + promotionId;
        }
    }

    // ✅ NEW: Activate promotion endpoint
    @PostMapping("/{promotionId}/activate")
    public String activatePromotion(@PathVariable Long promotionId,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("🟢 Activating promotion ID: {}", promotionId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Optional<Promotion> promotionOpt = promotionService.getPromotionById(promotionId);
            if (promotionOpt.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Promotion not found");
                return "redirect:/owner/promos";
            }

            Promotion promotion = promotionOpt.get();
            Long propertyId = promotion.getProperty().getId();

            // Verify ownership
            if (!promotion.getProperty().getOwner().getId().equals(user.get().getId())) {
                redirectAttributes.addFlashAttribute("error", "Access denied");
                return "redirect:/owner/promos";
            }

            Promotion activatedPromotion = promotionService.activatePromotion(promotionId);

            logger.info("✅ Successfully activated promotion ID: {}", promotionId);

            redirectAttributes.addFlashAttribute("success",
                    "Promotion '" + activatedPromotion.getTitle() + "' activated successfully!");
            return "redirect:/owner/promos/" + propertyId + "/list";

        } catch (Exception e) {
            logger.error("❌ Error activating promotion {}: {}", promotionId, e.getMessage());
            redirectAttributes.addFlashAttribute("error",
                    "Failed to activate promotion: " + e.getMessage());
            return "redirect:/owner/promos";
        }
    }

    // Deactivate promotion
    @PostMapping("/{promotionId}/deactivate")
    public String deactivatePromotion(@PathVariable Long promotionId,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("⏸️ Deactivating promotion ID: {}", promotionId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Optional<Promotion> promotionOpt = promotionService.getPromotionById(promotionId);
            if (promotionOpt.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Promotion not found");
                return "redirect:/owner/promos";
            }

            Promotion promotion = promotionOpt.get();
            Long propertyId = promotion.getProperty().getId();

            // Verify ownership
            if (!promotion.getProperty().getOwner().getId().equals(user.get().getId())) {
                redirectAttributes.addFlashAttribute("error", "Access denied");
                return "redirect:/owner/promos";
            }

            promotionService.deactivatePromotion(promotionId);

            logger.info("✅ Successfully deactivated promotion ID: {}", promotionId);

            redirectAttributes.addFlashAttribute("success",
                    "Promotion '" + promotion.getTitle() + "' deactivated successfully!");
            return "redirect:/owner/promos/" + propertyId + "/list";

        } catch (Exception e) {
            logger.error("❌ Error deactivating promotion {}: {}", promotionId, e.getMessage());
            redirectAttributes.addFlashAttribute("error",
                    "Failed to deactivate promotion: " + e.getMessage());
            return "redirect:/owner/promos";
        }
    }

    // Delete promotion
    @PostMapping("/delete/{promotionId}")
    public String deletePromotion(@PathVariable Long promotionId,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("🗑️ Deleting promotion ID: {}", promotionId);

            if (principal == null)
                return "redirect:/login";

            Optional<User> user = userService.findByEmail(principal.getName());
            if (user.isEmpty())
                return "redirect:/login";

            Optional<Promotion> promotionOpt = promotionService.getPromotionById(promotionId);
            if (promotionOpt.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Promotion not found");
                return "redirect:/owner/properties";
            }

            Promotion promotion = promotionOpt.get();
            Long propertyId = promotion.getProperty().getId();

            // Verify ownership
            if (!promotion.getProperty().getOwner().getId().equals(user.get().getId())) {
                redirectAttributes.addFlashAttribute("error", "Access denied");
                return "redirect:/owner/properties";
            }

            promotionService.deletePromotion(promotionId);

            logger.info("✅ Successfully deleted promotion ID: {}", promotionId);

            redirectAttributes.addFlashAttribute("success",
                    "Promotion '" + promotion.getTitle() + "' deleted successfully!");
            return "redirect:/owner/promos/" + propertyId + "/list";

        } catch (Exception e) {
            logger.error("❌ Error deleting promotion {}: {}", promotionId, e.getMessage());
            redirectAttributes.addFlashAttribute("error",
                    "Failed to delete promotion: " + e.getMessage());
            return "redirect:/owner/properties";
        }
    }

    // Debug endpoint for promotions
    @GetMapping("/debug/{propertyId}")
    @ResponseBody
    public Object debugPromotions(@PathVariable Long propertyId) {
        try {
            logger.info("🔍 Debugging promotions for property ID: {}", propertyId);
            return promotionService.debugPromotionData(propertyId);
        } catch (Exception e) {
            logger.error("❌ Error in promotion debug: {}", e.getMessage());
            return Map.of("error", e.getMessage());
        }
    }
}