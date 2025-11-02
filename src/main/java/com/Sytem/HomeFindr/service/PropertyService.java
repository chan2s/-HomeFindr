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

    // ADVANCED SEARCH - with multiple parameters (4 parameters)
    @Transactional(readOnly = true)
    public List<Property> searchProperties(String location, BigDecimal minPrice,
            BigDecimal maxPrice, String propertyType) {
        try {
            logger.info("Advanced search - Location: {}, Min Price: {}, Max Price: {}, Type: {}",
                    location, minPrice, maxPrice, propertyType);

            if ((location == null || location.trim().isEmpty()) &&
                    minPrice == null && maxPrice == null &&
                    (propertyType == null || propertyType.trim().isEmpty())) {
                return getAvailableProperties();
            }

            PropertyType type = null;
            if (propertyType != null && !propertyType.trim().isEmpty()) {
                try {
                    type = PropertyType.valueOf(propertyType.toUpperCase());
                } catch (IllegalArgumentException e) {
                    logger.warn("Invalid property type: {}", propertyType);
                    type = null;
                }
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

                boolean typeMatch = type == null || property.getPropertyType() == type;

                if (locationMatch && minPriceMatch && maxPriceMatch && typeMatch) {
                    filteredProperties.add(property);
                }
            }

            logger.info("Advanced search found {} properties", filteredProperties.size());
            return filteredProperties;

        } catch (Exception e) {
            logger.error("Error in advanced search:", e);
            return new ArrayList<>();
        }
    }

    // Get properties by owner - ADDED @Transactional
    @Transactional(readOnly = true)
    public List<Property> getPropertiesByOwner(User owner) {
        try {
            logger.info("Getting properties for owner ID: {}", owner.getId());
            List<Property> properties = propertyRepository.findByOwnerIdAndIsAvailableTrue(owner.getId());
            logger.info("Found {} properties for owner ID: {}", properties.size(), owner.getId());
            return properties;
        } catch (Exception e) {
            logger.error("Error getting properties by owner {}:", owner.getId(), e);
            return new ArrayList<>();
        }
    }

    // Get properties by owner ID
    @Transactional(readOnly = true)
    public List<Property> getPropertiesByOwner(Long ownerId) {
        try {
            List<Property> properties = propertyRepository.findByOwnerIdAndIsAvailableTrue(ownerId);
            logger.info("Found {} properties for owner ID: {}", properties.size(), ownerId);
            return properties;
        } catch (Exception e) {
            logger.error("Error getting properties by owner ID {}:", ownerId, e);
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
                logger.debug("Found property: ID={}, Title={}", property.getId(), property.getTitle());
            }
            return property;
        } catch (Exception e) {
            logger.error("Error getting property by ID {}:", id, e);
            return null;
        }
    }

    // Save property with images - FIXED VERSION
    @Transactional
    public Property saveProperty(Property property, MultipartFile[] images, User owner) throws IOException {
        logger.info("Starting property save process...");

        try {
            property.setOwner(owner);

            // Step 1: First save the property without images to get an ID
            Property savedProperty = propertyRepository.save(property);
            logger.info("✅ Property saved with ID: {}", savedProperty.getId());

            // Step 2: Handle images after property has been saved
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
                    // Update property with image URLs
                    savedProperty.setMainImageUrl(allImageUrls.get(0));
                    savedProperty.setImageUrls(String.join(",", allImageUrls));

                    // Save PropertyImage entities with the persisted property
                    savePropertyImages(savedProperty, allImageUrls, allFileNames);

                    // Update the property with image info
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

    // Save property images to PropertyImage entities - FIXED VERSION
    private void savePropertyImages(Property property, List<String> imageUrls, List<String> fileNames) {
        try {
            List<PropertyImage> propertyImages = new ArrayList<>();

            for (int i = 0; i < imageUrls.size(); i++) {
                PropertyImage propertyImage = new PropertyImage();
                propertyImage.setImageUrl(imageUrls.get(i));
                propertyImage.setFileName(fileNames.get(i));
                propertyImage.setProperty(property); // This property is now persisted
                propertyImages.add(propertyImage);
            }

            // Save all images at once
            propertyImageRepository.saveAll(propertyImages);
            logger.info("✅ Saved {} images for property ID: {}", propertyImages.size(), property.getId());
        } catch (Exception e) {
            logger.error("❌ Error saving property images:", e);
            throw e;
        }
    }

    // Save image file - returns both URL and filename
    public Map<String, String> saveImageWithDetails(MultipartFile image) throws IOException {
        try {
            Path uploadPath = Paths.get(UPLOAD_DIR);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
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

    // Legacy method for backward compatibility
    public String saveImage(MultipartFile image) throws IOException {
        Map<String, String> imageDetails = saveImageWithDetails(image);
        return imageDetails.get("url");
    }

    // Update property images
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
                    // Update PropertyImage entities first
                    propertyImageRepository.deleteByPropertyId(propertyId);
                    savePropertyImages(property, allImageUrls, allFileNames);

                    // Then update property with new main image and URLs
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

    // Get images for a property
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

    // Delete property images
    @Transactional
    public void deletePropertyImages(Long propertyId) {
        try {
            propertyImageRepository.deleteByPropertyId(propertyId);
            logger.info("✅ Deleted images for property ID: {}", propertyId);
        } catch (Exception e) {
            logger.error("Error deleting property images for ID {}:", propertyId, e);
        }
    }

    // Delete property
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

    // Update property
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

    // Get properties by city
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

    // Get featured properties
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

    // Get properties with images eagerly loaded
    @Transactional(readOnly = true)
    public List<Property> getPropertiesWithImages() {
        try {
            List<Property> properties = getAvailableProperties();
            for (Property property : properties) {
                property.setImages(getPropertyImages(property.getId()));
            }
            logger.info("Loaded {} properties with images", properties.size());
            return properties;
        } catch (Exception e) {
            logger.error("Error getting properties with images:", e);
            return new ArrayList<>();
        }
    }

    // Save property without images
    @Transactional
    public Property saveProperty(Property property) {
        try {
            Property saved = propertyRepository.save(property);
            logger.info("✅ Saved property with ID: {}", saved.getId());
            return saved;
        } catch (Exception e) {
            logger.error("Error saving property:", e);
            throw e;
        }
    }

    // Get property with images by ID
    @Transactional(readOnly = true)
    public Property getPropertyWithImages(Long id) {
        try {
            Property property = getPropertyById(id);
            if (property != null) {
                property.setImages(getPropertyImages(id));
            }
            return property;
        } catch (Exception e) {
            logger.error("Error getting property with images for ID {}:", id, e);
            return null;
        }
    }

    // Get properties by type
    @Transactional(readOnly = true)
    public List<Property> getPropertiesByType(PropertyType propertyType) {
        try {
            List<Property> results = propertyRepository.findByPropertyTypeAndIsAvailableTrue(propertyType);
            logger.info("Found {} properties of type: {}", results.size(), propertyType);
            return results;
        } catch (Exception e) {
            logger.error("Error getting properties by type {}:", propertyType, e);
            return new ArrayList<>();
        }
    }

    // Get properties within price range
    @Transactional(readOnly = true)
    public List<Property> getPropertiesByPriceRange(BigDecimal minPrice, BigDecimal maxPrice) {
        try {
            List<Property> results = propertyRepository.findByPricePerNightBetweenAndIsAvailableTrue(minPrice,
                    maxPrice);
            logger.info("Found {} properties in price range {} - {}", results.size(), minPrice, maxPrice);
            return results;
        } catch (Exception e) {
            logger.error("Error getting properties by price range {} - {}:", minPrice, maxPrice, e);
            return new ArrayList<>();
        }
    }

    // Debug method to check property data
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
                logger.info("Owner: {}", property.getOwner() != null ? property.getOwner().getEmail() : "NULL");
                logger.info("Main Image: {}", property.getMainImageUrl());
                logger.info("All Images: {}", property.getImageUrls());
                logger.info("Available: {}", property.getAvailable());
                logger.info("Status: {}", property.getStatus());
            } else {
                logger.warn("Property with ID {} not found", propertyId);
            }
        } catch (Exception e) {
            logger.error("Error debugging property data for ID {}:", propertyId, e);
        }
    }

    // Simple save method without images for testing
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

    // FIXED: Add the missing method that was causing the error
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
}