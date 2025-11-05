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

            // Register the resource handler
            registry.addResourceHandler("/properties/**")
                    .addResourceLocations(filePath);

            logger.info("✅ Static resource mapping configured:");
            logger.info("   URL Pattern: /properties/**");
            logger.info("   File Location: {}", filePath);
            logger.info("   Upload directory: {}", normalizedUploadDir);

            // Verify directory exists and create if needed
            Path dirPath = Paths.get(uploadDir);
            if (!Files.exists(dirPath)) {
                logger.info("🔧 Creating upload directory: {}", dirPath.toAbsolutePath());
                Files.createDirectories(dirPath);
                logger.info("✅ Upload directory created successfully");
            } else {
                logger.info("✅ Upload directory exists: {}", dirPath.toAbsolutePath());
            }

            // Test if we can list files
            try {
                List<String> files = Files.list(dirPath)
                        .map(p -> p.getFileName().toString())
                        .limit(10)
                        .collect(Collectors.toList());

                if (files.isEmpty()) {
                    logger.warn("⚠️ Upload directory is EMPTY - no images found");
                } else {
                    logger.info("📄 Files in upload directory (max 10):");
                    files.forEach(file -> logger.info("   - {}", file));
                }
            } catch (Exception e) {
                logger.error("❌ Error listing files in upload directory: {}", e.getMessage());
            }

        } catch (Exception e) {
            logger.error("❌ Error configuring static resources: {}", e.getMessage(), e);
        }
    }
}