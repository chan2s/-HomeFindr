package com.Sytem.HomeFindr.controller;

import com.Sytem.HomeFindr.entity.Property;
import com.Sytem.HomeFindr.service.PropertyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class HomeController {

    @Autowired
    private PropertyService propertyService;

    @GetMapping({ "/", "/home" })
    public String home(Model model) {
        // Get featured properties for the homepage
        List<Property> featuredProperties = propertyService.getFeaturedProperties();

        // Format image URLs for display
        for (Property property : featuredProperties) {
            if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                if (!property.getMainImageUrl().startsWith("/owner/properties/image/")) {
                    property.setMainImageUrl("/owner/properties/image/" + property.getMainImageUrl());
                }
            }
        }

        model.addAttribute("properties", featuredProperties);
        return "index"; // ✅ Return the landing page with dynamic properties
    }

    @GetMapping("/about")
    public String about() {
        return "about";
    }

    @GetMapping("/contact")
    public String contact() {
        return "contact";
    }

    @GetMapping("/featured")
    public String featured(Model model) {
        // Get featured properties for the featured page
        List<Property> featuredProperties = propertyService.getFeaturedProperties();

        // Format image URLs for display
        for (Property property : featuredProperties) {
            if (property.getMainImageUrl() != null && !property.getMainImageUrl().isEmpty()) {
                if (!property.getMainImageUrl().startsWith("/owner/properties/image/")) {
                    property.setMainImageUrl("/owner/properties/image/" + property.getMainImageUrl());
                }
            }
        }

        model.addAttribute("properties", featuredProperties);
        return "featured";
    }
}