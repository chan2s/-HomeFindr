package com.Sytem.HomeFindr.service;

import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.PropertyImage;
import com.Sytem.HomeFindr.entity.PropertyType;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.PropertyImageRepository;
import com.Sytem.HomeFindr.repository.PropertyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class PropertyService {

    private static final Logger logger = LoggerFactory.getLogger(PropertyService.class);

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private PropertyImageRepository propertyImageRepository;

    private final String UPLOAD_DIR = "D:\\HomeFindr\\PropertyUploads";

    // Get all properties
    @Transactional(readOnly = true)
    public List<Property> getAllProperties() {
        try {
            List<Property> properties = propertyRepository.findAll();
            logger.info("Retrieved {} properties from database", properties.size());
            return properties;
        } catch (Exception e) {
            logger.error("Error getting all properties:", e);
            return new ArrayList<>();
        }
    }

    // Get only available properties
    @Transactional(readOnly = true)
    public List<Property> getAvailableProperties() {
        try {
            List<Property> allProperties = propertyRepository.findAll();
            List<Property> availableProperties = new ArrayList<>();

            for (Property property : allProperties) {
                if (Boolean.TRUE.equals(property.getAvailable())) {
                    availableProperties.add(property);
                }
            }
            logger.info("Found {} available properties", availableProperties.size());
            return availableProperties;
        } catch (Exception e) {
            logger.error("Error getting available properties:", e);
            return new ArrayList<>();
        }
    }

    // SIMPLE SEARCH - by keyword only (single parameter)
    @Transactional(readOnly = true)
    public List<Property> searchProperties(String keyword) {
        try {
            if (keyword == null || keyword.trim().isEmpty()) {
                return getAvailableProperties();
            }
            List<Property> results = propertyRepository
                    .findByCityContainingIgnoreCaseOrProvinceContainingIgnoreCaseAndIsAvailableTrue(keyword, keyword);
            logger.info("Found {} properties for search: '{}'", results.size(), keyword);
            return results;
        } catch (Exception e) {
            logger.error("Error searching properties with keyword '{}':", keyword, e);
            return new ArrayList<>();
        }
    }

    // ✅ FIXED: ADVANCED SEARCH - Enhanced location matching
    @Transactional(readOnly = true)
    public List<Property> searchProperties(String location, BigDecimal minPrice,
            BigDecimal maxPrice, String propertyType) {
        try {
            logger.info("=== ADVANCED SEARCH STARTED ===");
            logger.info("Location: '{}', Min Price: {}, Max Price: {}, Type: {}",
                    location, minPrice, maxPrice, propertyType);

            // If all filters are empty, return all available properties
            if ((location == null || location.trim().isEmpty()) &&
                    minPrice == null && maxPrice == null &&
                    (propertyType == null || propertyType.trim().isEmpty())) {
                List<Property> allAvailable = getAvailableProperties();
                logger.info("No filters provided, returning {} available properties", allAvailable.size());
                return allAvailable;
            }

            // Parse property type
            PropertyType type = null;
            if (propertyType != null && !propertyType.trim().isEmpty()) {
                try {
                    type = PropertyType.valueOf(propertyType.toUpperCase());
                    logger.info("Property type parsed: {}", type);
                } catch (IllegalArgumentException e) {
                    logger.warn("Invalid property type: {}", propertyType);
                    type = null;
                }
            }

            List<Property> allAvailable = getAvailableProperties();
            List<Property> filteredProperties = new ArrayList<>();

            logger.info("Filtering from {} available properties", allAvailable.size());

            for (Property property : allAvailable) {
                // ✅ ENHANCED LOCATION MATCHING
                boolean locationMatch = true;
                if (location != null && !location.trim().isEmpty()) {
                    String searchLocation = location.toLowerCase().trim();
                    locationMatch = false; // Set to false initially

                    // Check city
                    if (property.getCity() != null &&
                            property.getCity().toLowerCase().contains(searchLocation)) {
                        locationMatch = true;
                        logger.debug("Property {} matched by city: {}", property.getId(), property.getCity());
                    }

                    // Check province
                    if (!locationMatch && property.getProvince() != null &&
                            property.getProvince().toLowerCase().contains(searchLocation)) {
                        locationMatch = true;
                        logger.debug("Property {} matched by province: {}", property.getId(), property.getProvince());
                    }

                    // Check full location field
                    if (!locationMatch && property.getLocation() != null &&
                            property.getLocation().toLowerCase().contains(searchLocation)) {
                        locationMatch = true;
                        logger.debug("Property {} matched by location: {}", property.getId(), property.getLocation());
                    }

                    // Check address
                    if (!locationMatch && property.getAddress() != null &&
                            property.getAddress().toLowerCase().contains(searchLocation)) {
                        locationMatch = true;
                        logger.debug("Property {} matched by address: {}", property.getId(), property.getAddress());
                    }
                }

                // ✅ PRICE MATCHING
                boolean minPriceMatch = true;
                if (minPrice != null) {
                    if (property.getPricePerNight() != null) {
                        minPriceMatch = property.getPricePerNight().compareTo(minPrice) >= 0;
                        logger.debug("Property {} price {} vs min {}: {}",
                                property.getId(), property.getPricePerNight(), minPrice, minPriceMatch);
                    } else {
                        minPriceMatch = false;
                    }
                }

                boolean maxPriceMatch = true;
                if (maxPrice != null) {
                    if (property.getPricePerNight() != null) {
                        maxPriceMatch = property.getPricePerNight().compareTo(maxPrice) <= 0;
                        logger.debug("Property {} price {} vs max {}: {}",
                                property.getId(), property.getPricePerNight(), maxPrice, maxPriceMatch);
                    } else {
                        maxPriceMatch = false;
                    }
                }

                // ✅ TYPE MATCHING
                boolean typeMatch = true;
                if (type != null) {
                    typeMatch = property.getPropertyType() == type;
                    logger.debug("Property {} type {} vs filter {}: {}",
                            property.getId(), property.getPropertyType(), type, typeMatch);
                }

                // Add property if all criteria match
                if (locationMatch && minPriceMatch && maxPriceMatch && typeMatch) {
                    filteredProperties.add(property);
                    logger.debug("✅ Property {} ADDED to results", property.getId());
                } else {
                    logger.debug("❌ Property {} EXCLUDED - Location:{}, MinPrice:{}, MaxPrice:{}, Type:{}",
                            property.getId(), locationMatch, minPriceMatch, maxPriceMatch, typeMatch);
                }
            }

            logger.info("=== SEARCH COMPLETED: Found {} matching properties ===", filteredProperties.size());
            return filteredProperties;

        } catch (Exception e) {
            logger.error("Error in advanced search:", e);
            return new ArrayList<>();
        }
    }

    // ✅ UPDATED: Get properties by owner - SIMPLE and ERROR-RESILIENT
    @Transactional(readOnly = true)
    public List<Property> getPropertiesByOwner(User owner) {
        try {
            if (owner == null || owner.getId() == null) {
                logger.warn("Owner or owner ID is null, returning empty list");
                return new ArrayList<>();
            }

            logger.info("Getting ALL properties for owner ID: {}", owner.getId());
            List<Property> properties = propertyRepository.findByOwnerId(owner.getId());

            if (properties == null) {
                properties = new ArrayList<>();
            }

            for (Property property : properties) {
                enhancePropertyImageUrls(property);
            }

            logger.info("Found {} properties for owner ID: {}", properties.size(), owner.getId());
            return properties;
        } catch (Exception e) {
            logger.error("Error getting properties by owner {}: {}", owner != null ? owner.getId() : "null",
                    e.getMessage());
            return new ArrayList<>();
        }
    }

    // ✅ NEW: Helper method to enhance property image URLs
    private void enhancePropertyImageUrls(Property property) {
        try {
            // For guest pages, we want to store just filenames so they can be served via
            // /properties/{filename}
            if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                String mainUrl = property.getMainImageUrl();
                // Extract just the filename for serving through static resources
                if (mainUrl.contains("/") || mainUrl.contains("\\")) {
                    String filename = mainUrl;
                    if (filename.contains("/")) {
                        filename = filename.substring(filename.lastIndexOf("/") + 1);
                    }
                    if (filename.contains("\\")) {
                        filename = filename.substring(filename.lastIndexOf("\\") + 1);
                    }
                    property.setMainImageUrl(filename);
                }
            }

            // Handle multiple image URLs
            if (property.getImageUrls() != null && !property.getImageUrls().isEmpty()) {
                List<String> formattedUrls = new ArrayList<>();
                String[] urls = property.getImageUrls().split(",");
                for (String url : urls) {
                    String trimmedUrl = url.trim();
                    if (!trimmedUrl.isEmpty()) {
                        // Extract just the filename
                        if (trimmedUrl.contains("/") || trimmedUrl.contains("\\")) {
                            String filename = trimmedUrl;
                            if (filename.contains("/")) {
                                filename = filename.substring(filename.lastIndexOf("/") + 1);
                            }
                            if (filename.contains("\\")) {
                                filename = filename.substring(filename.lastIndexOf("\\") + 1);
                            }
                            formattedUrls.add(filename);
                        } else {
                            formattedUrls.add(trimmedUrl);
                        }
                    }
                }
                property.setImageUrls(String.join(",", formattedUrls));
            }
        } catch (Exception e) {
            logger.warn("Error enhancing image URLs for property {}: {}", property.getId(), e.getMessage());
        }
    }

    // ✅ UPDATED: Get properties by owner ID - SIMPLE and ERROR-RESILIENT
    @Transactional(readOnly = true)
    public List<Property> getPropertiesByOwner(Long ownerId) {
        try {
            if (ownerId == null) {
                logger.warn("Owner ID is null, returning empty list");
                return new ArrayList<>();
            }

            logger.info("Getting ALL properties for owner ID: {}", ownerId);
            List<Property> properties = propertyRepository.findByOwnerId(ownerId);

            if (properties == null) {
                properties = new ArrayList<>();
            }

            for (Property property : properties) {
                enhancePropertyImageUrls(property);
            }

            logger.info("Found {} properties for owner ID: {}", properties.size(), ownerId);
            return properties;
        } catch (Exception e) {
            logger.error("Error getting properties by owner ID {}: {}", ownerId, e.getMessage());
            return new ArrayList<>();
        }
    }

    // Get property by ID
    @Transactional(readOnly = true)
    public Property getPropertyById(Long id) {
        try {
            Property property = propertyRepository.findById(id).orElse(null);
            if (property == null) {
                logger.warn("Property with ID {} not found", id);
            } else {
                enhancePropertyImageUrls(property);
                logger.debug("Found property: ID={}, Title={}, Lat={}, Lng={}, Images={}",
                        property.getId(), property.getTitle(), property.getLatitude(), property.getLongitude(),
                        property.getImageUrls());
            }
            return property;
        } catch (Exception e) {
            logger.error("Error getting property by ID {}:", id, e);
            return null;
        }
    }

    // Get property by ID - returns Optional
    @Transactional(readOnly = true)
    public Optional<Property> getPropertyByIdOptional(Long id) {
        try {
            Optional<Property> property = propertyRepository.findById(id);
            property.ifPresent(this::enhancePropertyImageUrls);
            return property;
        } catch (Exception e) {
            logger.error("Error getting property by ID {}:", id, e);
            return Optional.empty();
        }
    }

    // ✅ FIXED: Get property with images and coordinates
    @Transactional(readOnly = true)
    public Property getPropertyWithImages(Long id) {
        try {
            // Use findById to get the property with all fields including coordinates
            Property property = propertyRepository.findById(id).orElse(null);
            if (property != null) {
                // Enhance image URLs
                enhancePropertyImageUrls(property);
                // Load associated images if needed
                property.setImages(getPropertyImages(id));

                logger.info("✅ Loaded property with coordinates - ID: {}, Lat: {}, Lng: {}",
                        property.getId(), property.getLatitude(), property.getLongitude());
            } else {
                logger.warn("❌ Property not found with ID: {}", id);
            }
            return property;
        } catch (Exception e) {
            logger.error("Error getting property with images for ID {}:", id, e);
            return null;
        }
    }

    // ✅ UPDATED: Save property with images - SIMPLIFIED VERSION
    @Transactional
    public Property saveProperty(Property property, MultipartFile[] images, User owner) throws IOException {
        logger.info("Starting property save process...");

        try {
            property.setOwner(owner);

            Property savedProperty = propertyRepository.save(property);
            logger.info("✅ Property saved with ID: {}", savedProperty.getId());

            if (images != null && images.length > 0 && !images[0].isEmpty()) {
                List<String> allImageUrls = new ArrayList<>();
                List<String> allFileNames = new ArrayList<>();

                for (MultipartFile image : images) {
                    if (!image.isEmpty()) {
                        Map<String, String> imageDetails = saveImageWithDetails(image);
                        allImageUrls.add(imageDetails.get("url"));
                        allFileNames.add(imageDetails.get("filename"));
                    }
                }

                if (!allImageUrls.isEmpty()) {
                    savedProperty.setMainImageUrl(allImageUrls.get(0));
                    savedProperty.setImageUrls(String.join(",", allImageUrls));

                    savePropertyImages(savedProperty, allImageUrls, allFileNames);

                    savedProperty = propertyRepository.save(savedProperty);
                    logger.info("✅ Property images updated for ID: {}", savedProperty.getId());
                }
            }

            logger.info("✅ Property save process completed for ID: {}", savedProperty.getId());
            return savedProperty;

        } catch (Exception e) {
            logger.error("❌ Error saving property:", e);
            throw e;
        }
    }

    private void savePropertyImages(Property property, List<String> imageUrls, List<String> fileNames) {
        try {
            List<PropertyImage> propertyImages = new ArrayList<>();

            for (int i = 0; i < imageUrls.size(); i++) {
                PropertyImage propertyImage = new PropertyImage();
                propertyImage.setImageUrl(imageUrls.get(i));
                propertyImage.setFileName(fileNames.get(i));
                propertyImage.setProperty(property);
                propertyImages.add(propertyImage);
            }

            propertyImageRepository.saveAll(propertyImages);
            logger.info("✅ Saved {} images for property ID: {}", propertyImages.size(), property.getId());
        } catch (Exception e) {
            logger.error("❌ Error saving property images:", e);
            throw e;
        }
    }

    public Map<String, String> saveImageWithDetails(MultipartFile image) throws IOException {
        try {
            Path uploadPath = Paths.get(UPLOAD_DIR);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
                logger.info("Created upload directory: {}", uploadPath.toAbsolutePath());
            }

            String originalFilename = image.getOriginalFilename();
            String filename = UUID.randomUUID().toString() + "_" + originalFilename;
            Path filePath = uploadPath.resolve(filename);
            Files.copy(image.getInputStream(), filePath);

            Map<String, String> imageDetails = new HashMap<>();
            imageDetails.put("url", "/property-uploads/" + filename);
            imageDetails.put("filename", filename);

            logger.debug("✅ Image saved: {}", filename);
            return imageDetails;
        } catch (Exception e) {
            logger.error("❌ Error saving image:", e);
            throw e;
        }
    }

    public String saveImage(MultipartFile image) throws IOException {
        Map<String, String> imageDetails = saveImageWithDetails(image);
        return imageDetails.get("url");
    }

    @Transactional
    public Property updatePropertyImages(Long propertyId, MultipartFile[] images, User owner) throws IOException {
        try {
            Property property = getPropertyById(propertyId);
            if (property == null || !property.getOwner().getId().equals(owner.getId())) {
                throw new RuntimeException("Property not found or access denied");
            }

            if (images != null && images.length > 0 && !images[0].isEmpty()) {
                List<String> allImageUrls = new ArrayList<>();
                List<String> allFileNames = new ArrayList<>();

                for (MultipartFile image : images) {
                    if (!image.isEmpty()) {
                        Map<String, String> imageDetails = saveImageWithDetails(image);
                        allImageUrls.add(imageDetails.get("url"));
                        allFileNames.add(imageDetails.get("filename"));
                    }
                }

                if (!allImageUrls.isEmpty()) {
                    propertyImageRepository.deleteByPropertyId(propertyId);
                    savePropertyImages(property, allImageUrls, allFileNames);

                    property.setMainImageUrl(allImageUrls.get(0));
                    property.setImageUrls(String.join(",", allImageUrls));

                    property = propertyRepository.save(property);
                    logger.info("✅ Property images updated for ID: {}", propertyId);
                }
            }

            return property;
        } catch (Exception e) {
            logger.error("❌ Error updating property images:", e);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<PropertyImage> getPropertyImages(Long propertyId) {
        try {
            List<PropertyImage> images = propertyImageRepository.findByPropertyId(propertyId);
            logger.debug("Found {} images for property ID: {}", images.size(), propertyId);
            return images;
        } catch (Exception e) {
            logger.error("Error getting property images for ID {}:", propertyId, e);
            return new ArrayList<>();
        }
    }

    @Transactional
    public void deletePropertyImages(Long propertyId) {
        try {
            propertyImageRepository.deleteByPropertyId(propertyId);
            logger.info("✅ Deleted images for property ID: {}", propertyId);
        } catch (Exception e) {
            logger.error("Error deleting property images for ID {}:", propertyId, e);
        }
    }

    @Transactional
    public void deleteProperty(Long id) {
        try {
            deletePropertyImages(id);
            propertyRepository.deleteById(id);
            logger.info("✅ Deleted property with ID: {}", id);
        } catch (Exception e) {
            logger.error("Error deleting property with ID {}:", id, e);
            throw e;
        }
    }

    @Transactional
    public Property updateProperty(Property property) {
        try {
            if (property.getId() == null) {
                throw new RuntimeException("Property ID cannot be null for update");
            }
            Property updated = propertyRepository.save(property);
            logger.info("✅ Updated property with ID: {}", property.getId());
            return updated;
        } catch (Exception e) {
            logger.error("Error updating property:", e);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<Property> getPropertiesByCity(String city) {
        try {
            if (city == null || city.trim().isEmpty()) {
                return getAvailableProperties();
            }
            List<Property> results = propertyRepository.findByCityAndIsAvailableTrue(city);
            logger.info("Found {} properties in city: '{}'", results.size(), city);
            return results;
        } catch (Exception e) {
            logger.error("Error getting properties by city '{}':", city, e);
            return new ArrayList<>();
        }
    }

    @Transactional(readOnly = true)
    public List<Property> getFeaturedProperties() {
        try {
            List<Property> available = getAvailableProperties();
            List<Property> featured = new ArrayList<>();

            int count = Math.min(6, available.size());
            for (int i = 0; i < count; i++) {
                featured.add(available.get(i));
            }

            logger.info("Found {} featured properties", featured.size());
            return featured;
        } catch (Exception e) {
            logger.error("Error getting featured properties:", e);
            return new ArrayList<>();
        }
    }

    @Transactional(readOnly = true)
    public List<Property> getPropertiesWithImages() {
        try {
            List<Property> properties = getAvailableProperties();
            for (Property property : properties) {
                property.setImages(getPropertyImages(property.getId()));
                enhancePropertyImageUrls(property);
            }
            logger.info("Loaded {} properties with images", properties.size());
            return properties;
        } catch (Exception e) {
            logger.error("Error getting properties with images:", e);
            return new ArrayList<>();
        }
    }

    @Transactional
    public Property saveProperty(Property property) {
        try {
            if (property == null) {
                throw new IllegalArgumentException("Property cannot be null");
            }

            Property saved = propertyRepository.save(property);
            logger.info("✅ Saved property with ID: {}", saved.getId());
            logger.info("✅ Property image data - Main: {}, All: {}",
                    saved.getMainImageUrl(), saved.getImageUrls());
            return saved;
        } catch (Exception e) {
            logger.error("Error saving property:", e);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<Property> getPropertiesByType(PropertyType propertyType) {
        try {
            List<Property> results = propertyRepository.findByPropertyTypeAndIsAvailableTrue(propertyType);
            for (Property property : results) {
                enhancePropertyImageUrls(property);
            }
            logger.info("Found {} properties of type: {}", results.size(), propertyType);
            return results;
        } catch (Exception e) {
            logger.error("Error getting properties by type {}:", propertyType, e);
            return new ArrayList<>();
        }
    }

    @Transactional(readOnly = true)
    public List<Property> getPropertiesByPriceRange(BigDecimal minPrice, BigDecimal maxPrice) {
        try {
            List<Property> results = propertyRepository.findByPricePerNightBetweenAndIsAvailableTrue(minPrice,
                    maxPrice);
            for (Property property : results) {
                enhancePropertyImageUrls(property);
            }
            logger.info("Found {} properties in price range {} - {}", results.size(), minPrice, maxPrice);
            return results;
        } catch (Exception e) {
            logger.error("Error getting properties by price range {} - {}:", minPrice, maxPrice, e);
            return new ArrayList<>();
        }
    }

    @Transactional(readOnly = true)
    public void debugPropertyData(Long propertyId) {
        try {
            Property property = getPropertyById(propertyId);
            if (property != null) {
                logger.info("=== PROPERTY DEBUG INFO ===");
                logger.info("ID: {}", property.getId());
                logger.info("Title: {}", property.getTitle());
                logger.info("Description: {}", property.getDescription());
                logger.info("City: {}", property.getCity());
                logger.info("Location: {}", property.getLocation());
                logger.info("Price: {}", property.getPricePerNight());
                logger.info("Type: {}", property.getPropertyType());
                logger.info("Latitude: {}", property.getLatitude());
                logger.info("Longitude: {}", property.getLongitude());
                logger.info("Owner: {}", property.getOwner() != null ? property.getOwner().getEmail() : "NULL");
                logger.info("Main Image: {}", property.getMainImageUrl());
                logger.info("All Images: {}", property.getImageUrls());
                logger.info("Available: {}", property.getAvailable());
                logger.info("Status: {}", property.getStatus());
                logger.info("Total Images: {}", property.getImageUrlsAsList().size());
            } else {
                logger.warn("Property with ID {} not found", propertyId);
            }
        } catch (Exception e) {
            logger.error("Error debugging property data for ID {}:", propertyId, e);
        }
    }

    @Transactional
    public Property savePropertySimple(Property property, User owner) {
        try {
            property.setOwner(owner);
            Property saved = propertyRepository.save(property);
            logger.info("✅ Saved simple property with ID: {}", saved.getId());
            return saved;
        } catch (Exception e) {
            logger.error("Error saving simple property:", e);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<Property> searchProperties(String location, BigDecimal minPrice, BigDecimal maxPrice,
            PropertyType propertyType) {
        try {
            logger.info("Advanced search with enum - Location: {}, Min Price: {}, Max Price: {}, Type: {}",
                    location, minPrice, maxPrice, propertyType);

            if ((location == null || location.trim().isEmpty()) &&
                    minPrice == null && maxPrice == null &&
                    propertyType == null) {
                return getAvailableProperties();
            }

            List<Property> allAvailable = getAvailableProperties();
            List<Property> filteredProperties = new ArrayList<>();

            for (Property property : allAvailable) {
                boolean locationMatch = location == null || location.trim().isEmpty() ||
                        (property.getCity() != null
                                && property.getCity().toLowerCase().contains(location.toLowerCase()))
                        ||
                        (property.getLocation() != null
                                && property.getLocation().toLowerCase().contains(location.toLowerCase()));

                boolean minPriceMatch = minPrice == null ||
                        (property.getPricePerNight() != null && property.getPricePerNight().compareTo(minPrice) >= 0);

                boolean maxPriceMatch = maxPrice == null ||
                        (property.getPricePerNight() != null && property.getPricePerNight().compareTo(maxPrice) <= 0);

                boolean typeMatch = propertyType == null || property.getPropertyType() == propertyType;

                if (locationMatch && minPriceMatch && maxPriceMatch && typeMatch) {
                    filteredProperties.add(property);
                }
            }

            logger.info("Advanced search with enum found {} properties", filteredProperties.size());
            return filteredProperties;

        } catch (Exception e) {
            logger.error("Error in advanced search with enum:", e);
            return new ArrayList<>();
        }
    }

    public boolean isServiceWorking() {
        try {
            long count = propertyRepository.count();
            logger.info("Property service is working. Total properties in DB: {}", count);
            return true;
        } catch (Exception e) {
            logger.error("Property service check failed: {}", e.getMessage());
            return false;
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPropertiesBasicInfo(User owner) {
        try {
            List<Property> properties = getPropertiesByOwner(owner);
            List<Map<String, Object>> basicInfo = new ArrayList<>();

            for (Property property : properties) {
                Map<String, Object> info = new HashMap<>();
                info.put("id", property.getId());
                info.put("title", property.getTitle());
                info.put("city", property.getCity());
                info.put("location", property.getLocation());
                info.put("pricePerNight", property.getPricePerNight());
                info.put("mainImageUrl", property.getFormattedMainImageUrl());
                info.put("available", property.getAvailable());
                info.put("totalImages", property.getTotalImages());
                basicInfo.add(info);
            }

            return basicInfo;
        } catch (Exception e) {
            logger.error("Error getting basic property info: {}", e.getMessage());
            return new ArrayList<>();
        }
    }
}