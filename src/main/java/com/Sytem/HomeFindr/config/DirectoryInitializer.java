package com.Sytem.HomeFindr.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Paths;

@Component
public class DirectoryInitializer implements CommandLineRunner {

    @Value("${file.upload-dir:D:\\HomeFindr\\RegisterImageUpload}")
    private String uploadDir;

    @Override
    public void run(String... args) throws Exception {
        // Create main upload directory
        Files.createDirectories(Paths.get(uploadDir, "properties"));
        Files.createDirectories(Paths.get(uploadDir, "licenses"));

        System.out.println("✅ Upload directories created at: " + uploadDir);
        System.out.println("✅ Properties directory: " + Paths.get(uploadDir, "properties").toString());
        System.out.println("✅ Licenses directory: " + Paths.get(uploadDir, "licenses").toString());
    }
}