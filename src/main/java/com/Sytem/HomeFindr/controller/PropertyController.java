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
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.stream.Collectors;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
// import org.springframework.security.core.userdetails.UserDetails;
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
                // ✅ NEW: Add pricePerMonth to API response
                propertyData.put("pricePerMonth", property.getPricePerMonth());
                propertyData.put("propertyType",
                        property.getPropertyType() != null ? property.getPropertyType().name() : "UNKNOWN");
                propertyData.put("bedrooms", property.getBedrooms());
                propertyData.put("bathrooms", property.getBathrooms());
                propertyData.put("maxGuests", property.getMaxGuests());

                // ✅ NEW: Add boarding house specific fields
                propertyData.put("roomCount", property.getRoomCount());
                propertyData.put("bedsPerRoom", property.getBedsPerRoom());
                propertyData.put("rentType", property.getRentType() != null ? property.getRentType().name() : null);
                propertyData.put("totalCapacity", property.getTotalCapacity());
                propertyData.put("capacityInfo", property.getCapacityInfo());
                propertyData.put("rentTypeDescription", property.getRentTypeDescription());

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

            logger.info("🔍 Looking for PROPERTY image: {}", cleanFilename);

            // ✅ ONLY search property image locations
            Path[] possiblePaths = {
                    Paths.get(uploadDir).resolve(cleanFilename), // Root: D:\HomeFindr\PropertyUploads\
                    Paths.get(uploadDir).resolve("properties").resolve(cleanFilename) // properties subfolder
            };

            for (Path filePath : possiblePaths) {
                filePath = filePath.normalize();
                logger.info("  Checking property location: {}", filePath.toAbsolutePath());

                Resource resource = new UrlResource(filePath.toUri());

                if (resource.exists() && resource.isReadable()) {
                    String contentType = determineContentType(cleanFilename);
                    logger.info("✅ Found and serving PROPERTY image from: {} (Content-Type: {})",
                            filePath.toAbsolutePath(), contentType);
                    return ResponseEntity.ok()
                            .contentType(MediaType.parseMediaType(contentType))
                            .body(resource);
                }
            }

            logger.warn("❌ PROPERTY image not found: {}", cleanFilename);
            return ResponseEntity.notFound().build();

        } catch (Exception e) {
            logger.error("❌ Error serving PROPERTY image {}: {}", filename, e.getMessage());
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

            // ✅ NEW: Add property types and rent types for dropdown
            model.addAttribute("propertyTypes", Property.PropertyType.values());
            model.addAttribute("rentTypes", Property.RentType.values());

        } catch (Exception e) {
            logger.error("Error loading user for add property form: {}", e.getMessage());
            // Add default values on error
            model.addAttribute("userDisplayName", "User");
            model.addAttribute("userFullName", "User");
            model.addAttribute("property", new Property());
            model.addAttribute("propertyTypes", Property.PropertyType.values());
            model.addAttribute("rentTypes", Property.RentType.values());
        }

        return "owner/add-property";
    }

    // ✅ FIXED: Add property with proper price validation based on property type
    @PostMapping("/add")
    public String addProperty(
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam String address,
            @RequestParam String city,
            @RequestParam String location,
            @RequestParam(required = false) String pricePerNight, // ✅ FIXED: Made optional
            @RequestParam(required = false) String pricePerMonth, // Monthly price for boarding houses
            @RequestParam String propertyType,
            @RequestParam(required = false) Integer roomCount,
            @RequestParam(required = false) Integer bedsPerRoom,
            @RequestParam(required = false) String rentType,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) Integer bedrooms,
            @RequestParam(required = false) Integer bathrooms,
            @RequestParam(required = false) Integer maxGuests,
            @RequestParam("images") MultipartFile[] images,
            @RequestParam(required = false) String hotelName, // ADD THIS LINE
            Principal principal,
            RedirectAttributes redirectAttributes) {

        logger.info("=== ADD PROPERTY FORM SUBMISSION ===");
        logger.info("Received pricePerNight parameter: '{}'", pricePerNight);
        logger.info("Received pricePerMonth parameter: '{}'", pricePerMonth);
        logger.info("Received property type: {}", propertyType);
        logger.info("Received room count: {}, beds per room: {}, rent type: {}", roomCount, bedsPerRoom, rentType);
        logger.info("Received {} images", images != null ? images.length : 0);
        logger.info("Received hotel name: {}", hotelName); // ADD THIS LINE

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
                                    pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType,
                                    bedrooms, bathrooms,
                                    maxGuests, latitude, longitude, hotelName);
                            return "redirect:/owner/properties/add";
                        }

                        // Check if file is actually an image
                        if (!image.getContentType().startsWith("image/")) {
                            redirectAttributes.addAttribute("error",
                                    "File '" + image.getOriginalFilename()
                                            + "' is not a valid image file.");
                            preserveFormData(redirectAttributes, title, description, address, city, location, province,
                                    pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType,
                                    bedrooms, bathrooms,
                                    maxGuests, latitude, longitude, hotelName);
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
                            pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType, bedrooms,
                            bathrooms,
                            maxGuests, latitude, longitude, hotelName);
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
                                    pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType,
                                    bedrooms, bathrooms,
                                    maxGuests, latitude, longitude, hotelName);
                            return "redirect:/owner/properties/add";
                        }
                    }
                }

                if (processedImages == 0) {
                    redirectAttributes.addAttribute("error",
                            "No valid images were uploaded. Please select at least one image.");
                    preserveFormData(redirectAttributes, title, description, address, city, location, province,
                            pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType, bedrooms,
                            bathrooms,
                            maxGuests, latitude, longitude, hotelName);
                    return "redirect:/owner/properties/add";
                }
            } else {
                redirectAttributes.addAttribute("error", "Please select at least one image for your property.");
                preserveFormData(redirectAttributes, title, description, address, city, location, province,
                        pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType, bedrooms,
                        bathrooms, maxGuests,
                        latitude, longitude, hotelName);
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

            // ✅ FIXED: Enhanced price handling based on property type
            BigDecimal price = BigDecimal.ZERO;
            BigDecimal monthlyPrice = BigDecimal.ZERO;
            Property.PropertyType parsedPropertyType = Property.PropertyType.valueOf(propertyType);

            try {
                if (parsedPropertyType == Property.PropertyType.BOARDING_HOUSE) {
                    // For boarding houses, require pricePerMonth
                    if (pricePerMonth == null || pricePerMonth.trim().isEmpty()) {
                        logger.error("❌ Price per month parameter is null or empty for boarding house");
                        throw new IllegalArgumentException("Price per month is required for boarding houses");
                    }

                    // Process monthly price
                    String cleanMonthlyPrice = pricePerMonth.replaceAll("[₱,]", "").trim();
                    logger.info("🔍 Processing price per month value: '{}'", cleanMonthlyPrice);

                    if (!cleanMonthlyPrice.matches("-?\\d+(\\.\\d+)?")) {
                        logger.error("❌ Invalid price per month format after cleaning: '{}'", cleanMonthlyPrice);
                        throw new NumberFormatException("Invalid number format for price per month");
                    }

                    monthlyPrice = new BigDecimal(cleanMonthlyPrice).setScale(2, RoundingMode.HALF_UP);

                    // Validate monthly price
                    if (monthlyPrice.compareTo(BigDecimal.ZERO) < 0) {
                        throw new IllegalArgumentException("Price per month cannot be negative");
                    }
                    if (monthlyPrice.compareTo(new BigDecimal("99999999.99")) > 0) {
                        throw new IllegalArgumentException(
                                "Price per month is too high. Maximum allowed is 99,999,999.99");
                    }
                    if (monthlyPrice.compareTo(BigDecimal.ZERO) == 0) {
                        throw new IllegalArgumentException("Price per month cannot be zero");
                    }

                    logger.info("✅ Price per month validation successful: {}", monthlyPrice);

                    // Process pricePerNight if provided (optional for boarding houses)
                    if (pricePerNight != null && !pricePerNight.trim().isEmpty()) {
                        String cleanPrice = pricePerNight.replaceAll("[₱,]", "").trim();
                        if (!cleanPrice.matches("-?\\d+(\\.\\d+)?")) {
                            logger.error("❌ Invalid price per night format: '{}'", pricePerNight);
                            throw new NumberFormatException("Invalid number format for price per night");
                        }
                        price = new BigDecimal(cleanPrice).setScale(2, RoundingMode.HALF_UP);

                        if (price.compareTo(BigDecimal.ZERO) < 0) {
                            throw new IllegalArgumentException("Price per night cannot be negative");
                        }
                        logger.info("✅ Optional price per night validation successful: {}", price);
                    }

                } else {
                    // For hotels, require pricePerNight
                    if (pricePerNight == null || pricePerNight.trim().isEmpty()) {
                        logger.error("❌ Price per night parameter is null or empty for hotel");
                        throw new IllegalArgumentException("Price per night is required for hotels");
                    }

                    String cleanPrice = pricePerNight.trim();
                    logger.info("🔍 Processing price per night value: '{}'", cleanPrice);

                    // Remove any currency symbols or commas
                    cleanPrice = cleanPrice.replaceAll("[₱,]", "").trim();

                    if (!cleanPrice.matches("-?\\d+(\\.\\d+)?")) {
                        logger.error("❌ Invalid price per night format after cleaning: '{}'", cleanPrice);
                        throw new NumberFormatException("Invalid number format for price per night");
                    }

                    price = new BigDecimal(cleanPrice).setScale(2, RoundingMode.HALF_UP);

                    // Validate price is positive
                    if (price.compareTo(BigDecimal.ZERO) < 0) {
                        throw new IllegalArgumentException("Price per night cannot be negative");
                    }

                    // Validate price is reasonable (not too high) - max for decimal(10,2) is
                    // 99,999,999.99
                    if (price.compareTo(new BigDecimal("99999999.99")) > 0) {
                        throw new IllegalArgumentException(
                                "Price per night is too high. Maximum allowed is 99,999,999.99");
                    }

                    // Validate price is not zero
                    if (price.compareTo(BigDecimal.ZERO) == 0) {
                        throw new IllegalArgumentException("Price per night cannot be zero");
                    }

                    logger.info("✅ Price per night validation successful: {}", price);
                }

            } catch (NumberFormatException e) {
                logger.error("❌ Invalid price format: '{}'", e.getMessage());
                redirectAttributes.addAttribute("error",
                        "Invalid price format. Please enter a valid number (e.g., 1500 or 1500.00).");
                preserveFormData(redirectAttributes, title, description, address, city, location, province,
                        pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType, bedrooms,
                        bathrooms, maxGuests,
                        latitude, longitude, hotelName);
                return "redirect:/owner/properties/add";
            } catch (IllegalArgumentException e) {
                logger.error("❌ Price validation failed: {}", e.getMessage());
                redirectAttributes.addAttribute("error", e.getMessage());
                preserveFormData(redirectAttributes, title, description, address, city, location, province,
                        pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType, bedrooms,
                        bathrooms, maxGuests,
                        latitude, longitude, hotelName);
                return "redirect:/owner/properties/add";
            }

            Property property = new Property();
            property.setTitle(title);
            property.setDescription(description);
            property.setAddress(address);
            property.setCity(city);
            property.setLocation(location);
            property.setProvince(province != null ? province : "");

            // ✅ FIXED: Set prices based on property type
            property.setPricePerNight(price);
            if (monthlyPrice != null && monthlyPrice.compareTo(BigDecimal.ZERO) > 0) {
                property.setPricePerMonth(monthlyPrice);
            }

            // Set property type
            property.setPropertyType(parsedPropertyType);

            // ADD THIS SECTION - Set hotel name for hotel properties
            if (parsedPropertyType == Property.PropertyType.HOTEL && hotelName != null && !hotelName.trim().isEmpty()) {
                property.setHotelName(hotelName.trim());
                logger.info("🏨 Set hotel name: {}", hotelName);
            }

            // ✅ NEW: Set boarding house specific fields
            if (parsedPropertyType == Property.PropertyType.BOARDING_HOUSE) {
                property.setRoomCount(roomCount != null ? roomCount : 1);
                property.setBedsPerRoom(bedsPerRoom != null ? bedsPerRoom : 1);

                if (rentType != null && !rentType.trim().isEmpty()) {
                    property.setRentType(Property.RentType.valueOf(rentType));
                } else {
                    property.setRentType(Property.RentType.PER_PERSON); // Default for boarding houses
                }

                // Calculate total capacity
                property.setTotalCapacity(property.calculateTotalCapacity());
                logger.info(
                        "✅ Boarding house setup: {} rooms × {} beds = {} total capacity, Rent Type: {}, Monthly Price: ₱{}",
                        property.getRoomCount(), property.getBedsPerRoom(), property.getTotalCapacity(),
                        property.getRentType(), property.getPricePerMonth());
            } else {
                // For hotels, use traditional fields
                property.setBedrooms(bedrooms != null ? bedrooms : 0);
                property.setBathrooms(bathrooms != null ? bathrooms : 0);
                property.setMaxGuests(maxGuests != null ? maxGuests : 1);
            }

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
                    pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType, bedrooms, bathrooms,
                    maxGuests,
                    latitude, longitude, hotelName);
            return "redirect:/owner/properties/add";

        } catch (Exception e) {
            logger.error("❌ Error adding property:", e);
            redirectAttributes.addAttribute("error", "Failed to add property: " + e.getMessage());
            preserveFormData(redirectAttributes, title, description, address, city, location, province,
                    pricePerNight, pricePerMonth, propertyType, roomCount, bedsPerRoom, rentType, bedrooms, bathrooms,
                    maxGuests,
                    latitude, longitude, hotelName);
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
            model.addAttribute("propertyTypes", Property.PropertyType.values());
            model.addAttribute("rentTypes", Property.RentType.values());

            logger.info("✅ Loaded edit form for property: {}", property.getTitle());
            return "owner/edit-property";

        } catch (Exception e) {
            logger.error("❌ Error loading edit form for property {}: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Error loading property");
            return "redirect:/owner/properties";
        }
    }

    // ✅ UPDATED: Update property with proper price validation
    @PostMapping("/edit/{id}")
    public String updateProperty(
            @PathVariable Long id,
            @RequestParam String title,
            @RequestParam String description,
            @RequestParam String address,
            @RequestParam String city,
            @RequestParam String location,
            @RequestParam(required = false) String pricePerNight, // ✅ FIXED: Made optional
            @RequestParam(required = false) String pricePerMonth, // Monthly price for boarding houses
            @RequestParam String propertyType,
            @RequestParam(required = false) Integer roomCount,
            @RequestParam(required = false) Integer bedsPerRoom,
            @RequestParam(required = false) String rentType,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) Integer bedrooms,
            @RequestParam(required = false) Integer bathrooms,
            @RequestParam(required = false) Integer maxGuests,
            @RequestParam("images") MultipartFile[] images,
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

            // ✅ FIXED: Enhanced price handling based on property type
            BigDecimal price = existingProperty.getPricePerNight();
            BigDecimal monthlyPrice = existingProperty.getPricePerMonth();
            Property.PropertyType parsedPropertyType = Property.PropertyType.valueOf(propertyType);

            try {
                if (parsedPropertyType == Property.PropertyType.BOARDING_HOUSE) {
                    // For boarding houses, require pricePerMonth
                    if (pricePerMonth == null || pricePerMonth.trim().isEmpty()) {
                        throw new IllegalArgumentException("Price per month is required for boarding houses");
                    }

                    // Process monthly price
                    String cleanMonthlyPrice = pricePerMonth.replaceAll("[₱,]", "").trim();
                    if (!cleanMonthlyPrice.matches("-?\\d+(\\.\\d+)?")) {
                        throw new NumberFormatException("Invalid number format for price per month");
                    }
                    monthlyPrice = new BigDecimal(cleanMonthlyPrice).setScale(2, RoundingMode.HALF_UP);

                    // Validate monthly price
                    if (monthlyPrice.compareTo(BigDecimal.ZERO) < 0) {
                        throw new IllegalArgumentException("Price per month cannot be negative");
                    }
                    if (monthlyPrice.compareTo(new BigDecimal("99999999.99")) > 0) {
                        throw new IllegalArgumentException(
                                "Price per month is too high. Maximum allowed is 99,999,999.99");
                    }
                    if (monthlyPrice.compareTo(BigDecimal.ZERO) == 0) {
                        throw new IllegalArgumentException("Price per month cannot be zero");
                    }

                    logger.info("✅ Price per month validation successful: {}", monthlyPrice);

                    // Process pricePerNight if provided (optional for boarding houses)
                    if (pricePerNight != null && !pricePerNight.trim().isEmpty()) {
                        String cleanPrice = pricePerNight.replaceAll("[₱,]", "").trim();
                        if (!cleanPrice.matches("-?\\d+(\\.\\d+)?")) {
                            throw new NumberFormatException("Invalid number format for price per night");
                        }
                        price = new BigDecimal(cleanPrice).setScale(2, RoundingMode.HALF_UP);
                    }

                } else {
                    // For hotels, require pricePerNight
                    if (pricePerNight == null || pricePerNight.trim().isEmpty()) {
                        throw new IllegalArgumentException("Price per night is required for hotels");
                    }

                    // Process nightly price
                    String cleanPrice = pricePerNight.replaceAll("[₱,]", "").trim();
                    price = new BigDecimal(cleanPrice).setScale(2, RoundingMode.HALF_UP);

                    if (price.compareTo(BigDecimal.ZERO) < 0) {
                        throw new IllegalArgumentException("Price cannot be negative");
                    }
                }

            } catch (NumberFormatException e) {
                redirectAttributes.addFlashAttribute("error", "Invalid price format. Please enter a valid number.");
                return "redirect:/owner/properties/edit/" + id;
            } catch (IllegalArgumentException e) {
                redirectAttributes.addFlashAttribute("error", e.getMessage());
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

            // ✅ NEW: Set monthly price for boarding houses
            if (monthlyPrice != null && monthlyPrice.compareTo(BigDecimal.ZERO) > 0) {
                existingProperty.setPricePerMonth(monthlyPrice);
            }

            existingProperty.setPropertyType(parsedPropertyType);

            // ✅ NEW: Update boarding house specific fields
            if (parsedPropertyType == Property.PropertyType.BOARDING_HOUSE) {
                existingProperty.setRoomCount(roomCount != null ? roomCount : 1);
                existingProperty.setBedsPerRoom(bedsPerRoom != null ? bedsPerRoom : 1);

                if (rentType != null && !rentType.trim().isEmpty()) {
                    existingProperty.setRentType(Property.RentType.valueOf(rentType));
                } else {
                    existingProperty.setRentType(Property.RentType.PER_PERSON);
                }

                existingProperty.setTotalCapacity(existingProperty.calculateTotalCapacity());
                logger.info(
                        "✅ Updated boarding house setup: {} rooms × {} beds = {} total capacity, Monthly Price: ₱{}",
                        existingProperty.getRoomCount(), existingProperty.getBedsPerRoom(),
                        existingProperty.getTotalCapacity(), existingProperty.getPricePerMonth());
            } else {
                // For hotels, use traditional fields
                existingProperty.setBedrooms(bedrooms != null ? bedrooms : 0);
                existingProperty.setBathrooms(bathrooms != null ? bathrooms : 0);
                existingProperty.setMaxGuests(maxGuests != null ? maxGuests : 1);
            }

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

    // ✅ UPDATED: preserveFormData method to include pricePerMonth
    private void preserveFormData(RedirectAttributes redirectAttributes,
            String title, String description, String address,
            String city, String location, String province, String pricePerNight,
            String pricePerMonth, String propertyType, Integer roomCount, Integer bedsPerRoom, String rentType,
            Integer bedrooms, Integer bathrooms, Integer maxGuests, Double latitude, Double longitude,
            String hotelName) {

        redirectAttributes.addAttribute("title", title);
        redirectAttributes.addAttribute("description", description);
        redirectAttributes.addAttribute("address", address);
        redirectAttributes.addAttribute("city", city);
        redirectAttributes.addAttribute("location", location);
        redirectAttributes.addAttribute("province", province);
        redirectAttributes.addAttribute("pricePerNight", pricePerNight);
        redirectAttributes.addAttribute("pricePerMonth", pricePerMonth); // ✅ NEW
        redirectAttributes.addAttribute("propertyType", propertyType);
        redirectAttributes.addAttribute("roomCount", roomCount);
        redirectAttributes.addAttribute("bedsPerRoom", bedsPerRoom);
        redirectAttributes.addAttribute("rentType", rentType);
        redirectAttributes.addAttribute("hotelName", hotelName);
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

    // In PropertyController.java - ADD ONLY THIS METHOD
    @GetMapping("/hotel/{hotelName}")
    public String viewHotelRooms(@AuthenticationPrincipal UserDetails userDetails,
            @PathVariable String hotelName,
            Model model) {
        try {
            logger.info("🔍 Viewing all rooms for hotel: {}", hotelName);

            if (userDetails == null) {
                return "redirect:/login";
            }

            User user = getUserFromUserDetails(userDetails);
            if (user == null) {
                return "redirect:/login?error=user_not_found";
            }

            model.addAttribute("user", user);

            // Get all available properties for this hotel
            List<Property> hotelProperties = propertyService.getPropertiesByHotelName(hotelName);
            logger.info("🏨 Found {} properties for hotel: {}", hotelProperties.size(), hotelName);

            // Fix image URLs
            for (Property property : hotelProperties) {
                if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                    if (!property.getMainImageUrl().startsWith("/owner/properties/image/")) {
                        property.setMainImageUrl("/owner/properties/image/" + property.getMainImageUrl());
                    }
                }
            }

            model.addAttribute("hotelName", hotelName);
            model.addAttribute("properties", hotelProperties);
            model.addAttribute("propertiesCount", hotelProperties.size());

            return "guest/hotel-rooms";
        } catch (Exception e) {
            logger.error("❌ ERROR in viewHotelRooms for hotel {}: ", hotelName, e);
            return "redirect:/guest/search?error=Unable to load hotel rooms";
        }
    }

    // Helper method to get User from UserDetails (add if not exists)
    private User getUserFromUserDetails(UserDetails userDetails) {
        if (userDetails == null) {
            return null;
        }
        Optional<User> userOptional = userService.findByEmail(userDetails.getUsername());
        return userOptional.orElse(null);
    }

    @GetMapping("/test")
    public String testPage() {
        return "redirect:/owner/properties";
    }
}