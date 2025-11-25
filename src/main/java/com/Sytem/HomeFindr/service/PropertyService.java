package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.PropertyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PropertyService {

    private static final Logger logger = LoggerFactory.getLogger(PropertyService.class);

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private UserService userService;

    // ✅ FIXED: Get featured properties for homepage
    public List<Property> getFeaturedProperties() {
        try {
            logger.info("🔍 Getting featured properties...");

            // Get all available properties
            List<Property> featuredProperties = propertyRepository.findByIsAvailableTrue();
            logger.info("✅ Found {} available properties", featuredProperties.size());

            // ✅ SAFE: Only sorting order changes, not the property data itself
            // Sort by rating (highest first), but include properties without ratings
            featuredProperties.sort((p1, p2) -> {
                Double rating1 = p1.getRating() != null ? p1.getRating() : 0.0;
                Double rating2 = p2.getRating() != null ? p2.getRating() : 0.0;
                return rating2.compareTo(rating1); // Descending order
            });

            // Limit to 6 properties for homepage
            if (featuredProperties.size() > 6) {
                featuredProperties = featuredProperties.subList(0, 6);
            }

            // ✅ SAFE: Image URLs remain untouched
            for (Property prop : featuredProperties) {
                logger.info("📸 Property '{}' has mainImage: {}",
                        prop.getTitle(),
                        prop.getMainImageUrl() != null ? "YES" : "NO");
            }

            logger.info("✅ Returning {} featured properties for homepage", featuredProperties.size());
            return featuredProperties;
        } catch (Exception e) {
            logger.error("❌ Error getting featured properties: {}", e.getMessage(), e);
            return new ArrayList<>();
        }
    }

    // ✅ NEW: Initialize property availability for all properties
    @Transactional
    public void initializePropertyAvailability() {
        List<Property> properties = propertyRepository.findAll();
        for (Property property : properties) {
            if (property.getAvailableBeds() == null || property.getAvailableRooms() == null) {
                if (property.isBoardingHouseType()) {
                    property.setAvailableBeds(property.getTotalCapacity());
                    property.setAvailableRooms(property.getRoomCount());
                } else {
                    property.setAvailableBeds(property.getMaxGuests());
                    property.setAvailableRooms(property.getBedrooms());
                }
                propertyRepository.save(property);
                logger.info("✅ Initialized availability for property: {}", property.getId());
            }
        }
    }

    // ✅ FIXED: Get property with images loaded
    public Property getPropertyWithImages(Long id) {
        try {
            Optional<Property> property = propertyRepository.findById(id);
            if (property.isPresent()) {
                Property prop = property.get();

                // ✅ FIX: Ensure availability fields are initialized
                if (prop.getAvailableBeds() == null || prop.getAvailableRooms() == null) {
                    if (prop.isBoardingHouseType()) {
                        prop.setAvailableBeds(prop.getTotalCapacity());
                        prop.setAvailableRooms(prop.getRoomCount());
                    } else {
                        prop.setAvailableBeds(prop.getMaxGuests());
                        prop.setAvailableRooms(prop.getBedrooms());
                    }
                    // Save the updated property
                    prop = propertyRepository.save(prop);
                    logger.info("✅ Initialized availability for property {}: {} beds, {} rooms",
                            id, prop.getAvailableBeds(), prop.getAvailableRooms());
                }

                // Ensure images are loaded (lazy loading might be an issue)
                if (prop.getImageUrls() != null && !prop.getImageUrls().isEmpty()) {
                    logger.info("✅ Loaded property {} with {} images", id, prop.getImageUrlsAsList().size());
                } else {
                    logger.info("✅ Loaded property {} (no additional images)", id);
                }

                return prop;
            } else {
                logger.warn("⚠️ Property not found with ID: {}", id);
                return null;
            }
        } catch (Exception e) {
            logger.error("❌ Error getting property with images for ID {}: {}", id, e.getMessage());
            return null;
        }
    }

    // ✅ FIXED: Search properties with multiple parameters (overloaded method)
    public List<Property> searchProperties(String location, BigDecimal minPrice, BigDecimal maxPrice,
            String propertyType) {
        try {
            List<Property> properties;

            if (location != null && !location.trim().isEmpty()) {
                // Use the repository search method with multiple parameters
                properties = propertyRepository.searchProperties(location, propertyType, maxPrice, null);
            } else {
                // ✅ FIXED: Changed method name
                properties = propertyRepository.findByIsAvailableTrue();
            }

            // Apply additional filters that aren't handled by repository
            List<Property> filteredProperties = new ArrayList<>();
            for (Property property : properties) {
                boolean matches = true;

                // Price filter (min price)
                if (minPrice != null && property.getPricePerNight() != null) {
                    if (property.getPricePerNight().compareTo(minPrice) < 0) {
                        matches = false;
                    }
                }

                if (matches) {
                    filteredProperties.add(property);
                }
            }

            logger.info("✅ Search found {} properties (Location: {}, Min: {}, Max: {}, Type: {})",
                    filteredProperties.size(), location, minPrice, maxPrice, propertyType);
            return filteredProperties;

        } catch (Exception e) {
            logger.error("❌ Error in property search: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Set commission rate based on property type
    public void setCommissionRateBasedOnType(Property property) {
        if (property.getCommissionRate() == null) {
            BigDecimal commissionRate = property.calculateDefaultCommissionRate();
            property.setCommissionRate(commissionRate);

            logger.info("💰 Set commission rate for {} property: {}%",
                    property.getPropertyType(), commissionRate);
        }
    }

    // ✅ FIXED: Save property with auto commission rate
    @Transactional
    public Property saveProperty(Property property) {
        try {
            // Set commission rate based on property type
            setCommissionRateBasedOnType(property);

            // ✅ NEW: Ensure total capacity is calculated for boarding houses
            if (property.isBoardingHouseType()) {
                property.setTotalCapacity(property.calculateTotalCapacity());
                logger.info("🏠 Boarding house capacity calculated: {} total beds", property.getTotalCapacity());
            }

            // ✅ FIX: Initialize availability if not set
            if (property.getAvailableBeds() == null) {
                if (property.isBoardingHouseType()) {
                    property.setAvailableBeds(property.getTotalCapacity());
                } else {
                    property.setAvailableBeds(property.getMaxGuests() != null ? property.getMaxGuests() : 0);
                }
            }

            if (property.getAvailableRooms() == null) {
                if (property.isBoardingHouseType()) {
                    property.setAvailableRooms(property.getRoomCount() != null ? property.getRoomCount() : 0);
                } else {
                    property.setAvailableRooms(property.getBedrooms() != null ? property.getBedrooms() : 0);
                }
            }

            // Save the property
            Property savedProperty = propertyRepository.save(property);

            logger.info("✅ Property saved with commission rate: {}% - {}",
                    savedProperty.getCommissionRate(), savedProperty.getCommissionRateDescription());
            logger.info("✅ Property availability: {} beds, {} rooms",
                    savedProperty.getAvailableBeds(), savedProperty.getAvailableRooms());

            return savedProperty;
        } catch (Exception e) {
            logger.error("❌ Error saving property: {}", e.getMessage());
            throw e;
        }
    }

    // ✅ FIXED: Get property by ID
    public Property getPropertyById(Long id) {
        try {
            Optional<Property> property = propertyRepository.findById(id);
            if (property.isPresent()) {
                Property prop = property.get();

                // ✅ FIX: Ensure availability is initialized
                if (prop.getAvailableBeds() == null || prop.getAvailableRooms() == null) {
                    if (prop.isBoardingHouseType()) {
                        prop.setAvailableBeds(prop.getTotalCapacity());
                        prop.setAvailableRooms(prop.getRoomCount());
                    } else {
                        prop.setAvailableBeds(prop.getMaxGuests());
                        prop.setAvailableRooms(prop.getBedrooms());
                    }
                    // Save the updated property
                    prop = propertyRepository.save(prop);
                    logger.info("✅ Initialized availability for property {}: {} beds, {} rooms",
                            id, prop.getAvailableBeds(), prop.getAvailableRooms());
                }

                logger.info("✅ Loaded property: {} (ID: {}) - Type: {}, Capacity: {}, Available Beds: {}",
                        prop.getTitle(), id, prop.getPropertyType(), prop.getCapacityInfo(), prop.getAvailableBeds());
                return prop;
            } else {
                logger.warn("⚠️ Property not found with ID: {}", id);
                return null;
            }
        } catch (Exception e) {
            logger.error("❌ Error getting property by ID {}: {}", id, e.getMessage());
            return null;
        }
    }

    // ✅ FIXED: Get all properties
    public List<Property> getAllProperties() {
        try {
            List<Property> properties = propertyRepository.findAll();
            logger.info("✅ Loaded {} properties", properties.size());
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting all properties: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Get properties by owner (Long version)
    public List<Property> getPropertiesByOwner(Long ownerId) {
        try {
            List<Property> properties = propertyRepository.findByOwnerId(ownerId);
            logger.info("✅ Loaded {} properties for owner ID: {}", properties.size(), ownerId);
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting properties for owner {}: {}", ownerId, e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Get properties by owner (User version)
    public List<Property> getPropertiesByOwner(User user) {
        try {
            List<Property> properties = propertyRepository.findByOwnerId(user.getId());
            logger.info("✅ Loaded {} properties for owner: {}", properties.size(), user.getEmail());
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting properties for owner {}: {}", user.getEmail(), e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Update property
    @Transactional
    public Property updateProperty(Long propertyId, Property propertyDetails) {
        try {
            Property property = propertyRepository.findById(propertyId)
                    .orElseThrow(() -> new RuntimeException("Property not found with ID: " + propertyId));

            // Update fields
            property.setTitle(propertyDetails.getTitle());
            property.setDescription(propertyDetails.getDescription());
            property.setLocation(propertyDetails.getLocation());
            property.setAddress(propertyDetails.getAddress());
            property.setCity(propertyDetails.getCity());
            property.setProvince(propertyDetails.getProvince());
            property.setPricePerNight(propertyDetails.getPricePerNight());
            property.setPropertyType(propertyDetails.getPropertyType());
            property.setBedrooms(propertyDetails.getBedrooms());
            property.setBathrooms(propertyDetails.getBathrooms());
            property.setMaxGuests(propertyDetails.getMaxGuests());

            // ✅ NEW: Update boarding house specific fields
            property.setRoomCount(propertyDetails.getRoomCount());
            property.setBedsPerRoom(propertyDetails.getBedsPerRoom());
            property.setRentType(propertyDetails.getRentType());
            property.setTotalCapacity(propertyDetails.getTotalCapacity());

            // ✅ FIX: Update availability fields with proper initialization
            if (propertyDetails.getAvailableBeds() == null) {
                if (property.isBoardingHouseType()) {
                    property.setAvailableBeds(property.getTotalCapacity());
                } else {
                    property.setAvailableBeds(property.getMaxGuests() != null ? property.getMaxGuests() : 0);
                }
            } else {
                property.setAvailableBeds(propertyDetails.getAvailableBeds());
            }

            if (propertyDetails.getAvailableRooms() == null) {
                if (property.isBoardingHouseType()) {
                    property.setAvailableRooms(property.getRoomCount() != null ? property.getRoomCount() : 0);
                } else {
                    property.setAvailableRooms(property.getBedrooms() != null ? property.getBedrooms() : 0);
                }
            } else {
                property.setAvailableRooms(propertyDetails.getAvailableRooms());
            }

            property.setLatitude(propertyDetails.getLatitude());
            property.setLongitude(propertyDetails.getLongitude());
            property.setAvailable(propertyDetails.getAvailable());
            property.setStatus(propertyDetails.getStatus());

            // ✅ FIXED: Update commission rate if property type changed
            if (propertyDetails.getPropertyType() != null &&
                    !propertyDetails.getPropertyType().equals(property.getPropertyType())) {
                property.setCommissionRate(propertyDetails.calculateDefaultCommissionRate());
                logger.info("💰 Updated commission rate to {}% for property type: {}",
                        property.getCommissionRate(), property.getPropertyType());
            }

            Property updatedProperty = propertyRepository.save(property);
            logger.info("✅ Updated property: {} (ID: {})", updatedProperty.getTitle(), propertyId);
            logger.info("✅ Updated availability: {} beds, {} rooms",
                    updatedProperty.getAvailableBeds(), updatedProperty.getAvailableRooms());
            return updatedProperty;

        } catch (Exception e) {
            logger.error("❌ Error updating property {}: {}", propertyId, e.getMessage());
            throw e;
        }
    }

    // ✅ FIXED: Delete property - REMOVED booking check to break circular dependency
    @Transactional
    public boolean deleteProperty(Long propertyId) {
        try {
            Property property = propertyRepository.findById(propertyId)
                    .orElseThrow(() -> new RuntimeException("Property not found"));

            propertyRepository.delete(property);
            logger.info("✅ Deleted property: {} (ID: {})", property.getTitle(), propertyId);
            return true;
        } catch (Exception e) {
            logger.error("❌ Error deleting property {}: {}", propertyId, e.getMessage());
            throw e;
        }
    }

    // ✅ FIXED: Update property availability
    @Transactional
    public Property updateProperty(Property property) {
        return propertyRepository.save(property);
    }

    // ✅ FIXED: Mark property as unavailable
    @Transactional
    public Property markPropertyAsUnavailable(Long propertyId) {
        try {
            Property property = propertyRepository.findById(propertyId)
                    .orElseThrow(() -> new RuntimeException("Property not found"));

            property.markAsBooked();
            Property updatedProperty = propertyRepository.save(property);

            logger.info("🔒 Marked property as unavailable: {} (ID: {})", property.getTitle(), propertyId);
            return updatedProperty;
        } catch (Exception e) {
            logger.error("❌ Error marking property as unavailable {}: {}", propertyId, e.getMessage());
            throw e;
        }
    }

    // ✅ FIXED: Mark property as available
    @Transactional
    public Property markPropertyAsAvailable(Long propertyId) {
        try {
            Property property = propertyRepository.findById(propertyId)
                    .orElseThrow(() -> new RuntimeException("Property not found"));

            property.markAsAvailable();
            Property updatedProperty = propertyRepository.save(property);

            logger.info("🔓 Marked property as available: {} (ID: {})", property.getTitle(), propertyId);
            return updatedProperty;
        } catch (Exception e) {
            logger.error("❌ Error marking property as available {}: {}", propertyId, e.getMessage());
            throw e;
        }
    }

    // ✅ FIXED: Get available properties
    public List<Property> getAvailableProperties() {
        try {
            // ✅ FIXED: Changed method name
            List<Property> properties = propertyRepository.findByIsAvailableTrue();
            logger.info("✅ Loaded {} available properties", properties.size());
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting available properties: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Search properties method - single parameter only
    public List<Property> searchProperties(String query) {
        try {
            List<Property> properties = propertyRepository.searchProperties(query);
            logger.info("✅ Found {} properties for query: '{}'", properties.size(), query);
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error searching properties with query '{}': {}", query, e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Advanced search with multiple parameters
    public List<Property> advancedSearch(String query, BigDecimal minPrice, BigDecimal maxPrice, String city,
            String propertyType) {
        try {
            List<Property> properties;

            if (query != null && !query.trim().isEmpty()) {
                // Search with query using the single parameter method
                properties = propertyRepository.searchProperties(query);
            } else {
                // ✅ FIXED: Changed method name
                properties = propertyRepository.findByIsAvailableTrue();
            }

            // Apply filters
            List<Property> filteredProperties = new ArrayList<>();
            for (Property property : properties) {
                boolean matches = true;

                // Price filter
                if (minPrice != null && property.getPricePerNight() != null) {
                    if (property.getPricePerNight().compareTo(minPrice) < 0) {
                        matches = false;
                    }
                }
                if (maxPrice != null && property.getPricePerNight() != null) {
                    if (property.getPricePerNight().compareTo(maxPrice) > 0) {
                        matches = false;
                    }
                }

                // City filter
                if (city != null && !city.trim().isEmpty() && property.getCity() != null) {
                    if (!property.getCity().toLowerCase().contains(city.toLowerCase())) {
                        matches = false;
                    }
                }

                // Property type filter
                if (propertyType != null && !propertyType.trim().isEmpty() && property.getPropertyType() != null) {
                    if (!property.getPropertyType().name().equalsIgnoreCase(propertyType)) {
                        matches = false;
                    }
                }

                if (matches) {
                    filteredProperties.add(property);
                }
            }

            logger.info("✅ Advanced search found {} properties", filteredProperties.size());
            return filteredProperties;

        } catch (Exception e) {
            logger.error("❌ Error in advanced search: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Get properties by city
    public List<Property> getPropertiesByCity(String city) {
        try {
            List<Property> properties = propertyRepository.findByCityIgnoreCase(city);
            logger.info("✅ Loaded {} properties in city: {}", properties.size(), city);
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting properties in city '{}': {}", city, e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Get properties by type
    public List<Property> getPropertiesByType(Property.PropertyType propertyType) {
        try {
            // ✅ FIXED: Changed to correct method name
            List<Property> properties = propertyRepository.findByPropertyTypeAndIsAvailableTrue(propertyType);
            logger.info("✅ Loaded {} properties of type: {}", properties.size(), propertyType);
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting properties of type '{}': {}", propertyType, e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Update property rating
    @Transactional
    public Property updatePropertyRating(Long propertyId, Double newRating) {
        try {
            Property property = propertyRepository.findById(propertyId)
                    .orElseThrow(() -> new RuntimeException("Property not found"));

            // Calculate new average rating
            int currentReviewCount = property.getReviewCount() != null ? property.getReviewCount() : 0;
            Double currentRating = property.getRating() != null ? property.getRating() : 0.0;

            double totalRating = currentRating * currentReviewCount + newRating;
            int newReviewCount = currentReviewCount + 1;
            double newAverageRating = totalRating / newReviewCount;

            property.setRating(newAverageRating);
            property.setReviewCount(newReviewCount);

            Property updatedProperty = propertyRepository.save(property);
            logger.info("⭐ Updated rating for property {}: {} ({} reviews)",
                    propertyId, newAverageRating, newReviewCount);

            return updatedProperty;

        } catch (Exception e) {
            logger.error("❌ Error updating rating for property {}: {}", propertyId, e.getMessage());
            throw e;
        }
    }

    // ✅ FIXED: Toggle property availability
    @Transactional
    public Property togglePropertyAvailability(Long propertyId) {
        try {
            Property property = propertyRepository.findById(propertyId)
                    .orElseThrow(() -> new RuntimeException("Property not found"));

            property.setAvailable(!property.isAvailable());
            Property updatedProperty = propertyRepository.save(property);

            String status = updatedProperty.isAvailable() ? "available" : "unavailable";
            logger.info("🔄 Toggled property {} to {}", propertyId, status);

            return updatedProperty;

        } catch (Exception e) {
            logger.error("❌ Error toggling availability for property {}: {}", propertyId, e.getMessage());
            throw e;
        }
    }

    // ✅ FIXED: Get properties with commission rate info
    public List<Property> getPropertiesWithCommissionInfo(Long ownerId) {
        try {
            List<Property> properties = propertyRepository.findByOwnerId(ownerId);

            for (Property property : properties) {
                logger.info("💰 Property '{}': {} - Commission: {}%",
                        property.getTitle(), property.getPropertyType(), property.getCommissionRate());
            }

            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting properties with commission info: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ NEW: Get boarding houses with capacity info
    public List<Property> getBoardingHousesWithCapacity() {
        try {
            // ✅ FIXED: Changed to correct method name
            List<Property> boardingHouses = propertyRepository
                    .findByPropertyTypeAndIsAvailableTrue(Property.PropertyType.BOARDING_HOUSE);

            for (Property bh : boardingHouses) {
                logger.info("🏠 Boarding House '{}': {} rooms × {} beds = {} total capacity, Rent Type: {}",
                        bh.getTitle(), bh.getRoomCount(), bh.getBedsPerRoom(), bh.getTotalCapacity(), bh.getRentType());
            }

            return boardingHouses;
        } catch (Exception e) {
            logger.error("❌ Error getting boarding houses with capacity: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: Handle image upload
    public List<String> handleImageUpload(MultipartFile[] images) throws IOException {
        List<String> imageUrls = new ArrayList<>();

        if (images == null || images.length == 0) {
            return imageUrls;
        }

        // Create upload directory if it doesn't exist
        Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
        if (!Files.exists(uploadPath)) {
            Files.createDirectories(uploadPath);
            logger.info("📁 Created upload directory: {}", uploadPath);
        }

        for (MultipartFile image : images) {
            if (!image.isEmpty()) {
                // Generate unique filename
                String originalFilename = image.getOriginalFilename();
                String fileExtension = "";
                if (originalFilename != null && originalFilename.contains(".")) {
                    fileExtension = originalFilename.substring(originalFilename.lastIndexOf("."));
                }
                String filename = UUID.randomUUID().toString() + fileExtension;

                // Save file
                Path filePath = uploadPath.resolve(filename);
                Files.copy(image.getInputStream(), filePath);

                // Store relative URL
                String imageUrl = "/uploads/properties/" + filename;
                imageUrls.add(imageUrl);

                logger.info("📸 Saved image: {}", filePath);
            }
        }

        logger.info("✅ Uploaded {} images", imageUrls.size());
        return imageUrls;
    }

    // In PropertyService.java - ADD ONLY THIS METHOD
    public List<Property> getPropertiesByHotelName(String hotelName) {
        try {
            List<Property> properties = propertyRepository.findByHotelNameAndAvailable(hotelName);
            logger.info("✅ Found {} available properties for hotel: {}", properties.size(), hotelName);
            return properties;
        } catch (Exception e) {
            logger.error("❌ Error getting properties for hotel {}: {}", hotelName, e.getMessage());
            return new ArrayList<>();
        }
    }

    private final String uploadDir = "uploads/properties";
}