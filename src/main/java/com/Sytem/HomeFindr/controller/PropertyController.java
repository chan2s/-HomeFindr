package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.PropertyType;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.PropertyService;
import com.Sytem.HomeFindr.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.Principal;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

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
        logger.info("=== PROPERTIES PAGE LOAD ===");

        try {
            if (principal == null) {
                logger.error("No authenticated user");
                model.addAttribute("error", "Please log in");
                return "owner/properties";
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isEmpty()) {
                logger.error("User not found in database: {}", email);
                model.addAttribute("error", "User not found");
                return "owner/properties";
            }

            User user = userOptional.get();
            model.addAttribute("user", user);
            logger.info("User loaded: {}", user.getEmail());

            List<Property> properties = new ArrayList<>();
            try {
                properties = propertyService.getPropertiesByOwner(user);
                logger.info("Found {} properties", properties.size());

                // Fix image URLs
                for (Property property : properties) {
                    if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                        String imageUrl = property.getMainImageUrl();

                        // Remove any existing prefixes
                        imageUrl = imageUrl.replace("property-uploads/", "")
                                .replace("properties/", "")
                                .replace("/properties/", "");

                        // Add the correct prefix
                        if (!imageUrl.startsWith("/properties/")) {
                            imageUrl = "/properties/" + imageUrl;
                        }

                        property.setMainImageUrl(imageUrl);
                        logger.info("Property {} - Fixed Image URL: {}", property.getId(), imageUrl);
                    }
                }
            } catch (Exception e) {
                logger.error("Error getting properties, using empty list", e);
                properties = new ArrayList<>();
            }

            model.addAttribute("properties", properties);
            logger.info("✅ PROPERTIES PAGE LOADED SUCCESSFULLY");
            return "owner/properties";

        } catch (Exception e) {
            logger.error("❌ CRITICAL ERROR in properties page:", e);
            model.addAttribute("error", "System error: " + e.getMessage());
            return "owner/properties";
        }
    }

    // Debug method to check image files
    private void debugImageFiles(Property property) {
        if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
            try {
                // Extract just the filename from the URL
                String imageUrl = property.getMainImageUrl();
                String filename = imageUrl;

                // Remove /properties/ prefix if present
                if (filename.startsWith("/properties/")) {
                    filename = filename.substring("/properties/".length());
                } else if (filename.startsWith("properties/")) {
                    filename = filename.substring("properties/".length());
                }

                Path filePath = Paths.get(uploadDir + "/properties/" + filename);
                boolean fileExists = Files.exists(filePath);

                logger.info("🔍 IMAGE DEBUG - Property {}:", property.getId());
                logger.info("   Database URL: {}", property.getMainImageUrl());
                logger.info("   Filename: {}", filename);
                logger.info("   Full path: {}", filePath.toString());
                logger.info("   File exists: {}", fileExists);

                if (!fileExists) {
                    // List what files actually exist in the directory
                    Path uploadPath = Paths.get(uploadDir + "/properties");
                    if (Files.exists(uploadPath)) {
                        List<String> files = Files.list(uploadPath)
                                .map(path -> path.getFileName().toString())
                                .collect(Collectors.toList());
                        logger.info("   Available files in directory: {}", files);
                    } else {
                        logger.error("   Upload directory does not exist: {}", uploadPath.toString());
                    }
                }
            } catch (Exception e) {
                logger.error("Error checking image file: {}", e.getMessage());
            }
        }
    }

    @GetMapping("/add")
    public String showAddPropertyForm(Model model, Principal principal) {
        logger.info("=== SHOW ADD PROPERTY FORM ===");

        try {
            if (principal == null) {
                return "redirect:/login";
            }

            String email = principal.getName();
            Optional<User> userOptional = userService.findByEmail(email);

            if (userOptional.isPresent()) {
                model.addAttribute("user", userOptional.get());
                logger.info("User loaded for add property form: {}", email);
            }

            return "owner/add-property";

        } catch (Exception e) {
            logger.error("Error loading add property form:", e);
            model.addAttribute("error", "Error loading form");
            return "owner/add-property";
        }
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
            @RequestParam(required = false) Integer bedrooms,
            @RequestParam(required = false) Integer bathrooms,
            @RequestParam(required = false) Integer maxGuests,
            @RequestParam(required = false) MultipartFile[] images,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        logger.info("=== ADD PROPERTY FORM SUBMISSION ===");

        try {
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

            BigDecimal price;
            try {
                price = new BigDecimal(pricePerNight);
                if (price.compareTo(BigDecimal.ZERO) < 0) {
                    throw new IllegalArgumentException("Price cannot be negative");
                }
            } catch (NumberFormatException e) {
                redirectAttributes.addAttribute("error", "Invalid price format. Please enter a valid number.");
                preserveFormData(redirectAttributes, title, description, address, city, location,
                        pricePerNight, propertyType, bedrooms, bathrooms, maxGuests);
                return "redirect:/owner/properties/add";
            }

            Property property = new Property();
            property.setTitle(title);
            property.setDescription(description);
            property.setAddress(address);
            property.setCity(city);
            property.setLocation(location);
            property.setPricePerNight(price);
            property.setPropertyType(PropertyType.valueOf(propertyType));
            property.setBedrooms(bedrooms != null ? bedrooms : 0);
            property.setBathrooms(bathrooms != null ? bathrooms : 0);
            property.setMaxGuests(maxGuests != null ? maxGuests : 1);
            property.setOwner(owner);
            property.setAvailable(true);

            List<String> imageUrls = new ArrayList<>();
            if (images != null && images.length > 0) {
                logger.info("Processing {} images", images.length);

                Path uploadPath = Paths.get(uploadDir + "/properties");
                if (!Files.exists(uploadPath)) {
                    Files.createDirectories(uploadPath);
                    logger.info("Created upload directory: {}", uploadPath.toString());
                }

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

                            // Store just the filename
                            imageUrls.add(uniqueFilename);

                            logger.info("Saved image: {} -> {}", originalFilename, uniqueFilename);

                        } catch (Exception e) {
                            logger.error("Failed to save image: {}", image.getOriginalFilename(), e);
                        }
                    }
                }

                if (!imageUrls.isEmpty()) {
                    // Store just the filename for main image
                    property.setMainImageUrl(imageUrls.get(0));
                    property.setImageUrls(String.join(",", imageUrls));
                    logger.info("Set main image: {}", property.getMainImageUrl());
                }
            }

            Property savedProperty = propertyService.saveProperty(property);
            logger.info("✅ Property saved successfully with ID: {}", savedProperty.getId());

            redirectAttributes.addFlashAttribute("success", "Property added successfully!");
            return "redirect:/owner/properties";

        } catch (IllegalArgumentException e) {
            redirectAttributes.addAttribute("error", "Invalid property type: " + propertyType);
            preserveFormData(redirectAttributes, title, description, address, city, location,
                    pricePerNight, propertyType, bedrooms, bathrooms, maxGuests);
            return "redirect:/owner/properties/add";

        } catch (Exception e) {
            logger.error("❌ Error adding property:", e);
            redirectAttributes.addAttribute("error", "Failed to add property: " + e.getMessage());
            preserveFormData(redirectAttributes, title, description, address, city, location,
                    pricePerNight, propertyType, bedrooms, bathrooms, maxGuests);
            return "redirect:/owner/properties/add";
        }
    }

    private void preserveFormData(RedirectAttributes redirectAttributes,
            String title, String description, String address,
            String city, String location, String pricePerNight,
            String propertyType, Integer bedrooms, Integer bathrooms,
            Integer maxGuests) {
        redirectAttributes.addAttribute("title", title);
        redirectAttributes.addAttribute("description", description);
        redirectAttributes.addAttribute("address", address);
        redirectAttributes.addAttribute("city", city);
        redirectAttributes.addAttribute("location", location);
        redirectAttributes.addAttribute("pricePerNight", pricePerNight);
        redirectAttributes.addAttribute("propertyType", propertyType);
        if (bedrooms != null)
            redirectAttributes.addAttribute("bedrooms", bedrooms);
        if (bathrooms != null)
            redirectAttributes.addAttribute("bathrooms", bathrooms);
        if (maxGuests != null)
            redirectAttributes.addAttribute("maxGuests", maxGuests);
    }

    @GetMapping("/debug-images")
    public String debugImages(Model model, Principal principal) {
        try {
            Path uploadPath = Paths.get(uploadDir + "/properties");
            List<String> fileInfo = new ArrayList<>();

            if (Files.exists(uploadPath)) {
                Files.list(uploadPath)
                        .forEach(path -> {
                            try {
                                String filename = path.getFileName().toString();
                                long size = Files.size(path);
                                String url = "/properties/" + filename;
                                fileInfo.add(filename + " (" + size + " bytes) - " + url);
                            } catch (Exception e) {
                                fileInfo.add(path.getFileName().toString() + " - ERROR: " + e.getMessage());
                            }
                        });
            } else {
                fileInfo.add("Directory does not exist: " + uploadPath.toString());
            }

            model.addAttribute("uploadDir", uploadDir);
            model.addAttribute("fileInfo", fileInfo);
            return "owner/debug-images";

        } catch (Exception e) {
            model.addAttribute("error", "Error reading directory: " + e.getMessage());
            return "owner/debug-images";
        }
    }

    @GetMapping("/test")
    public String testPage(Model model, Principal principal) {
        try {
            if (principal == null) {
                model.addAttribute("message", "No user logged in");
            } else {
                String email = principal.getName();
                Optional<User> userOptional = userService.findByEmail(email);
                if (userOptional.isPresent()) {
                    model.addAttribute("message", "User: " + userOptional.get().getEmail());
                } else {
                    model.addAttribute("message", "User not found: " + email);
                }
            }
            return "owner/test-page";
        } catch (Exception e) {
            model.addAttribute("message", "Error: " + e.getMessage());
            return "owner/test-page";
        }
    }

    @GetMapping("/test-add")
    public String testAddPropertyForm(Model model, Principal principal) {
        logger.info("=== TEST ADD PROPERTY FORM ===");

        try {
            if (principal != null) {
                String email = principal.getName();
                Optional<User> userOptional = userService.findByEmail(email);
                if (userOptional.isPresent()) {
                    model.addAttribute("user", userOptional.get());
                }
            }
            return "owner/test-add-property";
        } catch (Exception e) {
            model.addAttribute("error", "Error loading test form");
            return "owner/test-add-property";
        }
    }

    @GetMapping("/emergency")
    public String emergencyPage(Model model) {
        model.addAttribute("message", "Emergency page loaded successfully");
        return "owner/emergency-page";
    }
}