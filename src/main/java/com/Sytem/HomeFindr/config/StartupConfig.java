package com.Sytem.HomeFindr.config;

import com.Sytem.HomeFindr.service.PropertyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StartupConfig {

    private static final Logger logger = LoggerFactory.getLogger(StartupConfig.class);

    @Bean
    CommandLineRunner initializePropertyAvailability(PropertyService propertyService) {
        return args -> {
            try {
                logger.info("🚀 Initializing property availability...");
                propertyService.initializePropertyAvailability();
                logger.info("✅ Property availability initialization completed");
            } catch (Exception e) {
                logger.error("❌ Error initializing property availability: {}", e.getMessage());
            }
        };
    }
}