package com.Sytem.HomeFindr.controller.api;

import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.service.PropertyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/guest")
public class GuestApiController {

    @Autowired
    private PropertyService propertyService;

    // Search properties API (for AJAX calls)
    @GetMapping("/properties/search")
    public ResponseEntity<Map<String, Object>> searchPropertiesApi(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String propertyType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {

        List<Property> properties = propertyService.searchProperties(location, minPrice, maxPrice, propertyType);

        // Implement pagination
        int start = page * size;
        int end = Math.min(start + size, properties.size());
        List<Property> paginatedProperties = properties.subList(start, end);

        Map<String, Object> response = new HashMap<>();
        response.put("properties", paginatedProperties);
        response.put("totalProperties", properties.size());
        response.put("currentPage", page);
        response.put("totalPages", (int) Math.ceil((double) properties.size() / size));

        return ResponseEntity.ok(response);
    }

    // Get property details API
    @GetMapping("/properties/{id}")
    public ResponseEntity<?> getPropertyDetails(@AuthenticationPrincipal User user,
            @PathVariable Long id) {
        Property property = propertyService.getPropertyById(id);
        if (property == null || !property.getAvailable()) {
            return ResponseEntity.notFound().build();
        }

        Map<String, Object> response = new HashMap<>();
        response.put("property", property);
        response.put("user", user);

        return ResponseEntity.ok(response);
    }

    // Get properties by city API
    @GetMapping("/properties/city/{city}")
    public ResponseEntity<List<Property>> getPropertiesByCity(@AuthenticationPrincipal User user,
            @PathVariable String city) {
        List<Property> properties = propertyService.getPropertiesByCity(city);
        return ResponseEntity.ok(properties);
    }

    // Get featured properties (for homepage)
    @GetMapping("/properties/featured")
    public ResponseEntity<List<Property>> getFeaturedProperties(@AuthenticationPrincipal User user) {
        List<Property> featuredProperties = propertyService.getAvailableProperties()
                .stream()
                .limit(8)
                .toList();
        return ResponseEntity.ok(featuredProperties);
    }

    // Add property to favorites
    @PostMapping("/favorites/{propertyId}")
    public ResponseEntity<Map<String, String>> addToFavorites(@AuthenticationPrincipal User user,
            @PathVariable Long propertyId) {
        // You'll need to implement favorites functionality
        Map<String, String> response = new HashMap<>();
        response.put("message", "Property added to favorites");
        return ResponseEntity.ok(response);
    }

    // Remove property from favorites
    @DeleteMapping("/favorites/{propertyId}")
    public ResponseEntity<Map<String, String>> removeFromFavorites(@AuthenticationPrincipal User user,
            @PathVariable Long propertyId) {
        // You'll need to implement favorites functionality
        Map<String, String> response = new HashMap<>();
        response.put("message", "Property removed from favorites");
        return ResponseEntity.ok(response);
    }
}