package com.Sytem.HomeFindr.config;

import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import jakarta.servlet.MultipartConfigElement;

@Configuration
public class MultipartConfig {

    @Bean
    public MultipartConfigElement multipartConfigElement() {
        MultipartConfigFactory factory = new MultipartConfigFactory();

        // Set maximum file size (10MB per file)
        factory.setMaxFileSize(DataSize.ofMegabytes(10));

        // Set maximum request size (20MB total)
        factory.setMaxRequestSize(DataSize.ofMegabytes(20));

        // Set location for temporary files
        factory.setLocation("D:\\HomeFindr\\temp");

        return factory.createMultipartConfig();
    }
}