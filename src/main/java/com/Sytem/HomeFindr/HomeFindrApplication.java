package com.Sytem.HomeFindr;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootApplication
public class HomeFindrApplication {

	public static void main(String[] args) {
		SpringApplication.run(HomeFindrApplication.class, args);
	}

	// Add this bean to ensure PasswordEncoder is available everywhere
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}