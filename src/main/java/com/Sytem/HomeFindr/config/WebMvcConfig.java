package com.Sytem.HomeFindr.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private static final Logger logger = LoggerFactory.getLogger(WebMvcConfig.class);

    @Value("${file.upload-dir}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Map /properties/** to the actual file system location
        String propertiesPath = "file:" + uploadDir.replace("\\", "/") + "/properties/";

        registry.addResourceHandler("/properties/**")
                .addResourceLocations(propertiesPath);

        // Serve static resources
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/");

        logger.info("✅ Static resource mapping: /properties/** -> {}", propertiesPath);
    }
}