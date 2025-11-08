package com.Sytem.HomeFindr.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private static final Logger logger = LoggerFactory.getLogger(WebMvcConfig.class);

    @Value("${file.upload-dir}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        try {
            // ✅ FIXED: Ensure proper path formatting for Windows
            String normalizedUploadDir = uploadDir.endsWith("\\") ? uploadDir : uploadDir + "\\";

            // Remove any double slashes and ensure proper Windows path
            String filePath = "file:" + normalizedUploadDir.replace("\\", "/");

            // ✅ FIXED: Add properties subfolder mapping
            String propertiesFilePath = "file:" + normalizedUploadDir.replace("\\", "/") + "properties/";

            // Register the resource handler for guest pages
            registry.addResourceHandler("/properties/**")
                    .addResourceLocations(propertiesFilePath, filePath);

            logger.info("✅ Static resource mapping configured:");
            logger.info("   URL Pattern: /properties/**");
            logger.info("   File Locations: {}, {}", propertiesFilePath, filePath);
            logger.info("   Upload directory: {}", normalizedUploadDir);

            // Verify directories exist
            Path rootPath = Paths.get(uploadDir);
            Path propertiesPath = Paths.get(uploadDir, "properties");

            if (!Files.exists(rootPath)) {
                Files.createDirectories(rootPath);
                logger.info("🔧 Created root upload directory: {}", rootPath.toAbsolutePath());
            }

            if (!Files.exists(propertiesPath)) {
                Files.createDirectories(propertiesPath);
                logger.info("🔧 Created properties directory: {}", propertiesPath.toAbsolutePath());
            }

            // Test file listing
            try {
                List<String> rootFiles = Files.list(rootPath)
                        .map(p -> p.getFileName().toString())
                        .limit(10)
                        .collect(Collectors.toList());
                logger.info("📄 Files in root directory (max 10): {}", rootFiles);

                if (Files.exists(propertiesPath)) {
                    List<String> propertyFiles = Files.list(propertiesPath)
                            .map(p -> p.getFileName().toString())
                            .limit(10)
                            .collect(Collectors.toList());
                    logger.info("📄 Files in properties directory (max 10): {}", propertyFiles);
                }
            } catch (Exception e) {
                logger.warn("Could not list files: {}", e.getMessage());
            }

        } catch (Exception e) {
            logger.error("❌ Error configuring static resources: {}", e.getMessage(), e);
        }
    }
}