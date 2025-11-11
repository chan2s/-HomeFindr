package com.Sytem.HomeFindr.controller;

import java.util.HashMap;
import java.util.Map;
import java.nio.file.Files;
import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.PropertyService;
import com.Sytem.HomeFindr.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.stream.Collectors;

import java.security.Principal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Controller
@RequestMapping("/owner/properties")
public class PropertyController {

    private static final Logger logger = LoggerFactory.getLogger(PropertyController.class);

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private UserService userService;

    @Value("${file.upload-dir}")
    private String uploadDir;

    @GetMapping
    public String listProperties(Model model, Principal principal) {
        logger.info("=== PROPERTIES PAGE LOADED ===");

        // Always set empty properties initially
        List<Property> properties = new ArrayList<>();
        model.addAttribute("properties", properties);

        try {
            if (principal != null) {
                String email = principal.getName();
                Optional<User> userOptional = userService.findByEmail(email);

                if (userOptional.isPresent()) {
                    User user = userOptional.get();
                    model.addAttribute("user", user);
                    logger.info("User loaded: {}", user.getEmail());

                    // Try to load properties, but don't fail if error
                    try {
                        properties = propertyService.getPropertiesByOwner(user);
                        model.addAttribute("properties", properties);
                        logger.info("Successfully loaded {} properties", properties.size());

                        // Fix image URLs
                        for (Property property : properties) {
                            if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                                if (!property.getMainImageUrl().startsWith("/owner/properties/image/")) {
                                    property.setMainImageUrl("/owner/properties/image/" + property.getMainImageUrl());
                                }
                            }
                        }
                    } catch (Exception e) {
                        logger.warn("Could not load properties, but page still works: {}", e.getMessage());
                        // Keep empty properties list - page still works!
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Unexpected error, but page still works: {}", e.getMessage());
            // Page still works with empty properties!
        }

        return "owner/properties";
    }

    @GetMapping("/api/list")
    @ResponseBody
    public Map<String, Object> getPropertiesApi(Principal principal) {
        logger.info("=== API PROPERTIES REQUEST ===");

        Map<String, Object> response = new HashMap<>();
        List<Map<String, Object>> propertiesData = new ArrayList<>();

        try {
            if (principal == null) {
                response.put("success", false);
                response.put("message", "Not authenticated");
                response.put("properties", propertiesData);
                return response;
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isEmpty()) {
                response.put("success", false);
                response.put("message", "User not found");
                response.put("properties", propertiesData);
                return response;
            }

            User user = userOptional.get();
            List<Property> properties = propertyService.getPropertiesByOwner(user);

            // Convert to simple format for frontend
            for (Property property : properties) {
                Map<String, Object> propertyData = new HashMap<>();
                propertyData.put("id", property.getId());
                propertyData.put("title", property.getTitle());
                propertyData.put("description", property.getDescription());
                propertyData.put("city", property.getCity());
                propertyData.put("location", property.getLocation());
                propertyData.put("address", property.getAddress());
                propertyData.put("pricePerNight", property.getPricePerNight());
                propertyData.put("propertyType",
                        property.getPropertyType() != null ? property.getPropertyType().name() : "UNKNOWN");
                propertyData.put("bedrooms", property.getBedrooms());
                propertyData.put("bathrooms", property.getBathrooms());
                propertyData.put("maxGuests", property.getMaxGuests());
                propertyData.put("available", property.getAvailable());
                propertyData.put("latitude", property.getLatitude());
                propertyData.put("longitude", property.getLongitude());

                // ✅ FIXED: Extract just the filename, then serve through controller
                String mainImageUrl = property.getMainImageUrl();
                if (mainImageUrl != null && !mainImageUrl.isEmpty()) {
                    // Extract just the filename (remove any path prefixes)
                    String filename = mainImageUrl;
                    if (filename.contains("/")) {
                        filename = filename.substring(filename.lastIndexOf("/") + 1);
                    }
                    if (filename.contains("\\")) {
                        filename = filename.substring(filename.lastIndexOf("\\") + 1);
                    }
                    propertyData.put("mainImageUrl", "/owner/properties/image/" + filename);
                    logger.info("Main image URL: {} -> /owner/properties/image/{}", mainImageUrl, filename);
                } else {
                    propertyData.put("mainImageUrl", null);
                }

                // ✅ FIXED: Handle multiple images - extract filenames only
                List<String> allImageUrls = new ArrayList<>();
                if (property.getImageUrls() != null && !property.getImageUrls().trim().isEmpty()) {
                    String[] urls = property.getImageUrls().split(",");
                    for (String url : urls) {
                        String trimmedUrl = url.trim();
                        if (!trimmedUrl.isEmpty()) {
                            // Extract just the filename
                            String filename = trimmedUrl;
                            if (filename.contains("/")) {
                                filename = filename.substring(filename.lastIndexOf("/") + 1);
                            }
                            if (filename.contains("\\")) {
                                filename = filename.substring(filename.lastIndexOf("\\") + 1);
                            }
                            allImageUrls.add("/owner/properties/image/" + filename);
                            logger.info("Image URL: {} -> /owner/properties/image/{}", trimmedUrl, filename);
                        }
                    }
                }

                propertyData.put("imageUrls", String.join(",", allImageUrls));
                propertyData.put("totalImages", allImageUrls.size());

                propertiesData.add(propertyData);
            }

            response.put("success", true);
            response.put("message", "Properties loaded successfully");
            response.put("properties", propertiesData);
            logger.info("API returned {} properties", propertiesData.size());

        } catch (Exception e) {
            logger.error("Error in API: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "Error loading properties: " + e.getMessage());
            response.put("properties", propertiesData);
        }

        return response;
    }

    // ✅ FIXED: Check multiple locations for images
    @GetMapping("/image/{filename:.+}")
    @ResponseBody
    public ResponseEntity<Resource> serveImage(@PathVariable String filename) {
        try {
            // Remove any path prefixes if they exist
            String cleanFilename = filename;
            if (cleanFilename.contains("/")) {
                cleanFilename = cleanFilename.substring(cleanFilename.lastIndexOf("/") + 1);
            }
            if (cleanFilename.contains("\\")) {
                cleanFilename = cleanFilename.substring(cleanFilename.lastIndexOf("\\") + 1);
            }

            logger.info("🔍 Looking for image: {}", cleanFilename);

            // ✅ NEW: Try multiple locations
            Path[] possiblePaths = {
                    Paths.get(uploadDir).resolve(cleanFilename), // Root: D:\HomeFindr\PropertyUploads\
                    Paths.get(uploadDir).resolve("properties").resolve(cleanFilename), // properties subfolder
                    Paths.get(uploadDir).resolve("licenses").resolve(cleanFilename) // licenses subfolder
            };

            for (Path filePath : possiblePaths) {
                filePath = filePath.normalize();
                logger.info("  Checking: {}", filePath.toAbsolutePath());

                Resource resource = new UrlResource(filePath.toUri());

                if (resource.exists() && resource.isReadable()) {
                    String contentType = determineContentType(cleanFilename);
                    logger.info("✅ Found and serving image from: {} (Content-Type: {})", filePath.toAbsolutePath(),
                            contentType);
                    return ResponseEntity.ok()
                            .contentType(MediaType.parseMediaType(contentType))
                            .body(resource);
                }
            }

            logger.warn("❌ Image not found in any location: {}", cleanFilename);
            logger.warn("   Searched in:");
            for (Path path : possiblePaths) {
                logger.warn("     - {}", path.toAbsolutePath());
            }
            return ResponseEntity.notFound().build();

        } catch (Exception e) {
            logger.error("❌ Error serving image {}: {}", filename, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    private String determineContentType(String filename) {
        String lowerFilename = filename.toLowerCase();
        if (lowerFilename.endsWith(".png"))
            return "image/png";
        if (lowerFilename.endsWith(".jpg") || lowerFilename.endsWith(".jpeg"))
            return "image/jpeg";
        if (lowerFilename.endsWith(".gif"))
            return "image/gif";
        if (lowerFilename.endsWith(".webp"))
            return "image/webp";
        return "application/octet-stream";
    }

    // ✅ Enhanced debug endpoint
    @GetMapping("/debug-images")
    @ResponseBody
    public Map<String, Object> debugImages() {
        Map<String, Object> response = new HashMap<>();
        try {
            Path uploadPath = Paths.get(uploadDir);

            if (!Files.exists(uploadPath)) {
                response.put("error", "Upload directory does not exist: " + uploadPath.toAbsolutePath());
                return response;
            }

            // List files in root
            List<String> files = Files.list(uploadPath)
                    .map(p -> p.getFileName().toString())
                    .collect(Collectors.toList());

            response.put("uploadDirectory", uploadPath.toAbsolutePath().toString());
            response.put("totalFiles", files.size());
            response.put("files", files);

            // Check file accessibility
            List<Map<String, Object>> fileDetails = new ArrayList<>();
            for (String file : files) {
                Path filePath = uploadPath.resolve(file);
                Map<String, Object> fileInfo = new HashMap<>();
                fileInfo.put("filename", file);
                fileInfo.put("exists", Files.exists(filePath));
                fileInfo.put("readable", Files.isReadable(filePath));
                fileInfo.put("isDirectory", Files.isDirectory(filePath));

                if (Files.isDirectory(filePath)) {
                    // List files in subdirectory
                    try {
                        List<String> subFiles = Files.list(filePath)
                                .map(p -> p.getFileName().toString())
                                .collect(Collectors.toList());
                        fileInfo.put("subFiles", subFiles);
                        fileInfo.put("subFileCount", subFiles.size());
                    } catch (Exception e) {
                        fileInfo.put("subFilesError", e.getMessage());
                    }
                } else {
                    fileInfo.put("size", Files.size(filePath));
                }

                fileInfo.put("testUrl", "/owner/properties/image/" + file);
                fileDetails.add(fileInfo);
            }
            response.put("fileDetails", fileDetails);

        } catch (Exception e) {
            response.put("error", e.getMessage());
        }
        return response;
    }

    @GetMapping("/add")
    public String showAddPropertyForm(Model model, Principal principal) {
        logger.info("=== ADD PROPERTY FORM LOADED ===");

        try {
            if (principal != null) {
                String email = principal.getName();
                Optional<User> userOptional = userService.findByEmail(email);

                if (userOptional.isPresent()) {
                    User currentUser = userOptional.get();
                    model.addAttribute("user", currentUser);

                    // Add display name as separate attribute for template
                    model.addAttribute("userDisplayName", currentUser.getDisplayName());
                    model.addAttribute("userFullName", currentUser.getFullName());

                    logger.info("User loaded for add property form: {}", currentUser.getEmail());
                } else {
                    // Add default values if user not found
                    model.addAttribute("userDisplayName", "User");
                    model.addAttribute("userFullName", "User");
                }
            } else {
                // Add default values if not authenticated
                model.addAttribute("userDisplayName", "User");
                model.addAttribute("userFullName", "User");
            }

            // Add empty property object for form binding
            model.addAttribute("property", new Property());

        } catch (Exception e) {
            logger.error("Error loading user for add property form: {}", e.getMessage());
            // Add default values on error
            model.addAttribute("userDisplayName", "User");
            model.addAttribute("userFullName", "User");
            model.addAttribute("property", new Property());
        }

        return "owner/add-property";
    }

    @PostMapping("/add")
    public String addProperty(
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam String address,
            @RequestParam String city,
            @RequestParam String location,
            @RequestParam String pricePerNight,
            @RequestParam String propertyType,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) Integer bedrooms,
            @RequestParam(required = false) Integer bathrooms,
            @RequestParam(required = false) Integer maxGuests,
            @RequestParam("images") MultipartFile[] images, // Changed to required = true to ensure proper binding
            Principal principal,
            RedirectAttributes redirectAttributes) {

        logger.info("=== ADD PROPERTY FORM SUBMISSION ===");
        logger.info("Received pricePerNight parameter: '{}'", pricePerNight);
        logger.info("Received {} images", images != null ? images.length : 0);

        try {
            // ✅ FIXED: Enhanced image validation and processing
            List<String> imageFilenames = new ArrayList<>();

            if (images != null && images.length > 0) {
                logger.info("Processing {} uploaded images", images.length);

                long totalSize = 0;
                int validImageCount = 0;

                for (MultipartFile image : images) {
                    if (!image.isEmpty() && image.getSize() > 0) {
                        // Check individual file size (10MB limit)
                        if (image.getSize() > 10 * 1024 * 1024) {
                            redirectAttributes.addAttribute("error",
                                    "File '" + image.getOriginalFilename()
                                            + "' is too large. Maximum size is 10MB per file.");
                            preserveFormData(redirectAttributes, title, description, address, city, location, province,
                                    pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                            return "redirect:/owner/properties/add";
                        }

                        // Check if file is actually an image
                        if (!image.getContentType().startsWith("image/")) {
                            redirectAttributes.addAttribute("error",
                                    "File '" + image.getOriginalFilename()
                                            + "' is not a valid image file.");
                            preserveFormData(redirectAttributes, title, description, address, city, location, province,
                                    pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                            return "redirect:/owner/properties/add";
                        }

                        totalSize += image.getSize();
                        validImageCount++;
                    }
                }

                // Check total request size (20MB limit)
                if (totalSize > 20 * 1024 * 1024) {
                    redirectAttributes.addAttribute("error",
                            "Total files size too large (" + (totalSize / (1024 * 1024))
                                    + "MB). Maximum total size is 20MB.");
                    preserveFormData(redirectAttributes, title, description, address, city, location, province,
                            pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                    return "redirect:/owner/properties/add";
                }

                logger.info("Total upload size: {}MB for {} valid images", totalSize / (1024 * 1024), validImageCount);

                // ✅ FIXED: Save to properties subfolder for organization
                Path uploadPath = Paths.get(uploadDir).resolve("properties");
                if (!Files.exists(uploadPath)) {
                    Files.createDirectories(uploadPath);
                    logger.info("Created properties directory: {}", uploadPath.toAbsolutePath());
                }

                int processedImages = 0;
                for (MultipartFile image : images) {
                    if (!image.isEmpty() && image.getSize() > 0) {
                        try {
                            String originalFilename = image.getOriginalFilename();
                            String fileExtension = "";
                            if (originalFilename != null && originalFilename.contains(".")) {
                                fileExtension = originalFilename.substring(originalFilename.lastIndexOf("."));
                            }
                            String uniqueFilename = UUID.randomUUID().toString() + fileExtension;

                            Path filePath = uploadPath.resolve(uniqueFilename);
                            Files.copy(image.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

                            // ✅ Store ONLY the filename in database (controller will find it in properties
                            // folder)
                            imageFilenames.add(uniqueFilename);
                            processedImages++;
                            logger.info("✅ Saved image {}/{}: {} -> {}", processedImages, validImageCount,
                                    originalFilename, filePath.toAbsolutePath());

                        } catch (Exception e) {
                            logger.error("❌ Failed to save image: {}", image.getOriginalFilename(), e);
                            redirectAttributes.addAttribute("error",
                                    "Failed to save image: " + image.getOriginalFilename());
                            preserveFormData(redirectAttributes, title, description, address, city, location, province,
                                    pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                            return "redirect:/owner/properties/add";
                        }
                    }
                }

                if (processedImages == 0) {
                    redirectAttributes.addAttribute("error",
                            "No valid images were uploaded. Please select at least one image.");
                    preserveFormData(redirectAttributes, title, description, address, city, location, province,
                            pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                    return "redirect:/owner/properties/add";
                }
            } else {
                redirectAttributes.addAttribute("error", "Please select at least one image for your property.");
                preserveFormData(redirectAttributes, title, description, address, city, location, province,
                        pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                return "redirect:/owner/properties/add";
            }

            if (principal == null) {
                redirectAttributes.addAttribute("error", "Please log in to add properties");
                return "redirect:/owner/properties/add";
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isEmpty()) {
                redirectAttributes.addAttribute("error", "User not found");
                return "redirect:/owner/properties/add";
            }

            User owner = userOptional.get();

            // ✅ FIXED: Enhanced price handling with proper decimal(10,2) formatting
            BigDecimal price;
            try {
                // Check if pricePerNight is null, empty, or contains only whitespace
                if (pricePerNight == null || pricePerNight.trim().isEmpty()) {
                    logger.error("❌ Price parameter is null or empty");
                    throw new IllegalArgumentException("Price is required. Please enter a valid amount.");
                }

                String cleanPrice = pricePerNight.trim();
                logger.info("🔍 Processing price value: '{}'", cleanPrice);

                // Remove any currency symbols or commas
                cleanPrice = cleanPrice.replaceAll("[₱,]", "").trim();

                // Check if it's a valid number (allows decimals)
                if (!cleanPrice.matches("-?\\d+(\\.\\d+)?")) {
                    logger.error("❌ Invalid price format after cleaning: '{}'", cleanPrice);
                    throw new NumberFormatException("Invalid number format");
                }

                // Parse to BigDecimal with proper scale for decimal(10,2)
                price = new BigDecimal(cleanPrice);

                // Set scale to 2 decimal places with rounding
                price = price.setScale(2, RoundingMode.HALF_UP);

                // Validate price is positive
                if (price.compareTo(BigDecimal.ZERO) < 0) {
                    throw new IllegalArgumentException("Price cannot be negative");
                }

                // Validate price is reasonable (not too high) - max for decimal(10,2) is
                // 99,999,999.99
                if (price.compareTo(new BigDecimal("99999999.99")) > 0) {
                    throw new IllegalArgumentException("Price is too high. Maximum allowed is 99,999,999.99");
                }

                // Validate price is not zero
                if (price.compareTo(BigDecimal.ZERO) == 0) {
                    throw new IllegalArgumentException("Price cannot be zero");
                }

                logger.info("✅ Price validation successful: {} (formatted for decimal(10,2))", price);

            } catch (NumberFormatException e) {
                logger.error("❌ Invalid price format: '{}'", pricePerNight);
                redirectAttributes.addAttribute("error", "Invalid price format '" + pricePerNight
                        + "'. Please enter a valid number (e.g., 1500 or 1500.00).");
                preserveFormData(redirectAttributes, title, description, address, city, location, province,
                        pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                return "redirect:/owner/properties/add";
            } catch (IllegalArgumentException e) {
                logger.error("❌ Price validation failed: {}", e.getMessage());
                redirectAttributes.addAttribute("error", e.getMessage());
                preserveFormData(redirectAttributes, title, description, address, city, location, province,
                        pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
                return "redirect:/owner/properties/add";
            }

            Property property = new Property();
            property.setTitle(title);
            property.setDescription(description);
            property.setAddress(address);
            property.setCity(city);
            property.setLocation(location);
            property.setProvince(province != null ? province : "");

            // ✅ FIXED: Set the properly formatted price
            property.setPricePerNight(price);

            property.setPropertyType(com.Sytem.HomeFindr.entity.Property.PropertyType.valueOf(propertyType));
            property.setBedrooms(bedrooms != null ? bedrooms : 0);
            property.setBathrooms(bathrooms != null ? bathrooms : 0);
            property.setMaxGuests(maxGuests != null ? maxGuests : 1);
            property.setOwner(owner);
            property.setAvailable(true);

            if (latitude != null && longitude != null) {
                property.setLatitude(latitude);
                property.setLongitude(longitude);
                logger.info("📍 Property coordinates set: {}, {}", latitude, longitude);
            }

            // ✅ FIXED: Set image URLs after successful upload
            if (!imageFilenames.isEmpty()) {
                property.setMainImageUrl(imageFilenames.get(0));
                property.setImageUrls(String.join(",", imageFilenames));
                logger.info("✅ Set main image: {}", property.getMainImageUrl());
                logger.info("✅ Total images saved: {}", imageFilenames.size());
                logger.info("✅ Image URLs stored: {}", property.getImageUrls());
            }

            Property savedProperty = propertyService.saveProperty(property);
            logger.info("✅ Property saved successfully with ID: {}", savedProperty.getId());

            redirectAttributes.addFlashAttribute("success",
                    "Property added successfully with " + imageFilenames.size() + " images!");
            return "redirect:/owner/properties";

        } catch (IllegalArgumentException e) {
            redirectAttributes.addAttribute("error", "Invalid property type: " + propertyType);
            preserveFormData(redirectAttributes, title, description, address, city, location, province,
                    pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
            return "redirect:/owner/properties/add";

        } catch (Exception e) {
            logger.error("❌ Error adding property:", e);
            redirectAttributes.addAttribute("error", "Failed to add property: " + e.getMessage());
            preserveFormData(redirectAttributes, title, description, address, city, location, province,
                    pricePerNight, propertyType, bedrooms, bathrooms, maxGuests, latitude, longitude);
            return "redirect:/owner/properties/add";
        }
    }

    // ✅ NEW: Show edit property form
    @GetMapping("/edit/{id}")
    public String showEditPropertyForm(@PathVariable Long id, Principal principal, Model model,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("📝 Loading edit form for property ID: {}", id);

            if (principal == null) {
                return "redirect:/login";
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isEmpty()) {
                return "redirect:/login";
            }

            User user = userOptional.get();
            Property property = propertyService.getPropertyById(id);

            if (property == null) {
                logger.warn("Property not found with ID: {}", id);
                redirectAttributes.addFlashAttribute("error", "Property not found");
                return "redirect:/owner/properties";
            }

            // Verify ownership
            if (!property.getOwner().getId().equals(user.getId())) {
                logger.warn("User {} attempted to edit property {} they don't own", user.getEmail(), id);
                redirectAttributes.addFlashAttribute("error", "Access denied");
                return "redirect:/owner/properties";
            }

            model.addAttribute("property", property);
            model.addAttribute("user", user);

            logger.info("✅ Loaded edit form for property: {}", property.getTitle());
            return "owner/edit-property";

        } catch (Exception e) {
            logger.error("❌ Error loading edit form for property {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Error loading property");
            return "redirect:/owner/properties";
        }
    }

    // ✅ NEW: Update property
    @PostMapping("/edit/{id}")
    public String updateProperty(
            @PathVariable Long id,
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam String address,
            @RequestParam String city,
            @RequestParam String location,
            @RequestParam String pricePerNight,
            @RequestParam String propertyType,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) Integer bedrooms,
            @RequestParam(required = false) Integer bathrooms,
            @RequestParam(required = false) Integer maxGuests,
            @RequestParam("images") MultipartFile[] images, // Changed to ensure proper binding
            @RequestParam(required = false) String existingImages,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        logger.info("=== UPDATE PROPERTY FORM SUBMISSION ===");

        try {
            if (principal == null) {
                redirectAttributes.addFlashAttribute("error", "Please log in to update properties");
                return "redirect:/owner/properties";
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "User not found");
                return "redirect:/owner/properties";
            }

            User user = userOptional.get();

            // Verify ownership
            Property existingProperty = propertyService.getPropertyById(id);
            if (existingProperty == null || !existingProperty.getOwner().getId().equals(user.getId())) {
                redirectAttributes.addFlashAttribute("error", "Property not found or access denied");
                return "redirect:/owner/properties";
            }

            BigDecimal price;
            try {
                // Clean and parse price for decimal(10,2)
                String cleanPrice = pricePerNight.replaceAll("[₱,]", "").trim();
                price = new BigDecimal(cleanPrice).setScale(2, RoundingMode.HALF_UP);

                if (price.compareTo(BigDecimal.ZERO) < 0) {
                    throw new IllegalArgumentException("Price cannot be negative");
                }
            } catch (NumberFormatException e) {
                redirectAttributes.addFlashAttribute("error", "Invalid price format. Please enter a valid number.");
                return "redirect:/owner/properties/edit/" + id;
            }

            // Update property fields
            existingProperty.setTitle(title);
            existingProperty.setDescription(description);
            existingProperty.setAddress(address);
            existingProperty.setCity(city);
            existingProperty.setLocation(location);
            existingProperty.setProvince(province != null ? province : "");
            existingProperty.setPricePerNight(price);
            existingProperty.setPropertyType(com.Sytem.HomeFindr.entity.Property.PropertyType.valueOf(propertyType));
            existingProperty.setBedrooms(bedrooms != null ? bedrooms : 0);
            existingProperty.setBathrooms(bathrooms != null ? bathrooms : 0);
            existingProperty.setMaxGuests(maxGuests != null ? maxGuests : 1);

            if (latitude != null && longitude != null) {
                existingProperty.setLatitude(latitude);
                existingProperty.setLongitude(longitude);
            }

            // ✅ FIXED: Handle image updates properly
            List<String> allImageFilenames = new ArrayList<>();

            // Keep existing images if provided
            if (existingImages != null && !existingImages.trim().isEmpty()) {
                String[] existingImageArray = existingImages.split(",");
                for (String image : existingImageArray) {
                    if (!image.trim().isEmpty()) {
                        allImageFilenames.add(image.trim());
                    }
                }
                logger.info("Keeping {} existing images", allImageFilenames.size());
            }

            // Add new images
            if (images != null && images.length > 0) {
                logger.info("Processing {} new images for update", images.length);

                Path uploadPath = Paths.get(uploadDir).resolve("properties");
                if (!Files.exists(uploadPath)) {
                    Files.createDirectories(uploadPath);
                }

                int newImagesAdded = 0;
                for (MultipartFile image : images) {
                    if (!image.isEmpty() && image.getSize() > 0) {
                        try {
                            String originalFilename = image.getOriginalFilename();
                            String fileExtension = "";
                            if (originalFilename != null && originalFilename.contains(".")) {
                                fileExtension = originalFilename.substring(originalFilename.lastIndexOf("."));
                            }
                            String uniqueFilename = UUID.randomUUID().toString() + fileExtension;

                            Path filePath = uploadPath.resolve(uniqueFilename);
                            Files.copy(image.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

                            allImageFilenames.add(uniqueFilename);
                            newImagesAdded++;
                            logger.info("✅ Added new image: {}", filePath.toAbsolutePath());

                        } catch (Exception e) {
                            logger.error("❌ Failed to save new image: {}", image.getOriginalFilename(), e);
                        }
                    }
                }
                logger.info("Successfully added {} new images", newImagesAdded);
            }

            // Update image URLs
            if (!allImageFilenames.isEmpty()) {
                existingProperty.setMainImageUrl(allImageFilenames.get(0));
                existingProperty.setImageUrls(String.join(",", allImageFilenames));
                logger.info("✅ Updated images: {} total images", allImageFilenames.size());
            } else {
                // If no images remain, clear image fields
                existingProperty.setMainImageUrl(null);
                existingProperty.setImageUrls(null);
                logger.info("No images remaining, cleared image fields");
            }

            Property updatedProperty = propertyService.updateProperty(id, existingProperty);
            logger.info("✅ Property updated successfully: {} (ID: {})", updatedProperty.getTitle(), id);

            redirectAttributes.addFlashAttribute("success", "Property updated successfully!");
            return "redirect:/owner/properties";

        } catch (IllegalArgumentException e) {
            logger.error("❌ Invalid property type: {}", propertyType, e);
            redirectAttributes.addFlashAttribute("error", "Invalid property type: " + propertyType);
            return "redirect:/owner/properties/edit/" + id;

        } catch (Exception e) {
            logger.error("❌ Error updating property {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to update property: " + e.getMessage());
            return "redirect:/owner/properties/edit/" + id;
        }
    }

    // ✅ NEW: Delete property
    @PostMapping("/delete/{id}")
    public String deleteProperty(@PathVariable Long id, Principal principal, RedirectAttributes redirectAttributes) {
        try {
            logger.info("🗑️ Attempting to delete property ID: {}", id);

            if (principal == null) {
                redirectAttributes.addFlashAttribute("error", "Please log in to delete properties");
                return "redirect:/owner/properties";
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "User not found");
                return "redirect:/owner/properties";
            }

            User user = userOptional.get();

            // Verify ownership
            Property property = propertyService.getPropertyById(id);
            if (property == null) {
                redirectAttributes.addFlashAttribute("error", "Property not found");
                return "redirect:/owner/properties";
            }

            if (!property.getOwner().getId().equals(user.getId())) {
                logger.warn("User {} attempted to delete property {} they don't own", user.getEmail(), id);
                redirectAttributes.addFlashAttribute("error", "Access denied");
                return "redirect:/owner/properties";
            }

            propertyService.deleteProperty(id);
            logger.info("✅ Property deleted successfully: {} (ID: {})", property.getTitle(), id);

            redirectAttributes.addFlashAttribute("success", "Property deleted successfully!");
            return "redirect:/owner/properties";

        } catch (Exception e) {
            logger.error("❌ Error deleting property {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to delete property: " + e.getMessage());
            return "redirect:/owner/properties";
        }
    }

    // ✅ NEW: Toggle property availability
    @PostMapping("/toggle-availability/{id}")
    public String toggleAvailability(@PathVariable Long id, Principal principal,
            RedirectAttributes redirectAttributes) {
        try {
            logger.info("🔄 Toggling availability for property ID: {}", id);

            if (principal == null) {
                redirectAttributes.addFlashAttribute("error", "Please log in");
                return "redirect:/owner/properties";
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "User not found");
                return "redirect:/owner/properties";
            }

            User user = userOptional.get();

            // Verify ownership
            Property property = propertyService.getPropertyById(id);
            if (property == null || !property.getOwner().getId().equals(user.getId())) {
                redirectAttributes.addFlashAttribute("error", "Property not found or access denied");
                return "redirect:/owner/properties";
            }

            Property updatedProperty = propertyService.togglePropertyAvailability(id);
            String status = updatedProperty.isAvailable() ? "available" : "unavailable";

            logger.info("✅ Toggled property {} to {}", id, status);
            redirectAttributes.addFlashAttribute("success",
                    "Property '" + updatedProperty.getTitle() + "' is now " + status);

            return "redirect:/owner/properties";

        } catch (Exception e) {
            logger.error("❌ Error toggling availability for property {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Failed to update availability");
            return "redirect:/owner/properties";
        }
    }

    private void preserveFormData(RedirectAttributes redirectAttributes,
            String title, String description, String address,
            String city, String location, String province, String pricePerNight,
            String propertyType, Integer bedrooms, Integer bathrooms,
            Integer maxGuests, Double latitude, Double longitude) {

        redirectAttributes.addAttribute("title", title);
        redirectAttributes.addAttribute("description", description);
        redirectAttributes.addAttribute("address", address);
        redirectAttributes.addAttribute("city", city);
        redirectAttributes.addAttribute("location", location);
        redirectAttributes.addAttribute("province", province);
        redirectAttributes.addAttribute("pricePerNight", pricePerNight);
        redirectAttributes.addAttribute("propertyType", propertyType);

        if (bedrooms != null)
            redirectAttributes.addAttribute("bedrooms", bedrooms);
        if (bathrooms != null)
            redirectAttributes.addAttribute("bathrooms", bathrooms);
        if (maxGuests != null)
            redirectAttributes.addAttribute("maxGuests", maxGuests);
        if (latitude != null)
            redirectAttributes.addAttribute("latitude", latitude);
        if (longitude != null)
            redirectAttributes.addAttribute("longitude", longitude);
    }

    @GetMapping("/test")
    public String testPage() {
        return "redirect:/owner/properties";
    }
}