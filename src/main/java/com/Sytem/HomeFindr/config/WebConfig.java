package com.Sytem.HomeFindr.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${file.upload-dir:D:\\HomeFindr\\RegisterImageUpload}")
    private String uploadDir;

    @Value("${file.property-upload-dir:D:\\HomeFindr\\PropertyUploads}")
    private String propertyUploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // For registration images
        String fileUrlPath = "file:" + uploadDir.replace("\\", "/") + "/";
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(fileUrlPath);

        // For property images - serve from both root and properties subfolder
        String propertyFileUrlPath = "file:" + propertyUploadDir.replace("\\", "/") + "/";
        registry.addResourceHandler("/properties/**")
                .addResourceLocations(
                        propertyFileUrlPath,
                        propertyFileUrlPath + "properties/");

        System.out.println("Serving registration files from: " + fileUrlPath);
        System.out.println("Serving property files from: " + propertyFileUrlPath);
        System.out.println("Also serving property files from: " + propertyFileUrlPath + "properties/");
    }
}