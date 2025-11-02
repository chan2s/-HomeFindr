package com.Sytem.HomeFindr.security;

import com.Sytem.HomeFindr.entity.User;
import com.Sytem.HomeFindr.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    @Autowired
    private UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        System.out.println("=== 🔐 AUTHENTICATION DEBUG START ===");
        System.out.println("Looking for user with email: " + email);

        try {
            Optional<User> userOptional = userRepository.findByEmail(email);

            if (userOptional.isEmpty()) {
                System.out.println("❌ USER NOT FOUND in database: " + email);
                // Let's check what users exist in the database
                List<User> allUsers = userRepository.findAll();
                System.out.println("📊 All users in database:");
                allUsers.forEach(u -> System.out
                        .println(" - " + u.getEmail() + " | " + u.getRole() + " | enabled: " + u.isEnabled()));
                throw new UsernameNotFoundException("User not found with email: " + email);
            }

            User user = userOptional.get();
            System.out.println("✅ USER FOUND:");
            System.out.println("   ID: " + user.getId());
            System.out.println("   Email: " + user.getEmail());
            System.out.println("   Full Name: " + user.getFullName());
            System.out.println("   Role: " + user.getRole());
            System.out.println("   Enabled: " + user.isEnabled());
            System.out.println("   Password Hash: " + user.getPassword());
            System.out.println(
                    "   Password Length: " + (user.getPassword() != null ? user.getPassword().length() : "NULL"));

            // Test password encoding
            BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
            boolean passwordMatches = encoder.matches("password", user.getPassword());
            System.out.println("   Password 'password' matches hash: " + passwordMatches);

            System.out.println("=== 🔐 AUTHENTICATION DEBUG END ===");

            return org.springframework.security.core.userdetails.User.builder()
                    .username(user.getEmail())
                    .password(user.getPassword())
                    .roles(user.getRole().name())
                    .disabled(!user.isEnabled())
                    .build();

        } catch (Exception e) {
            System.out.println("❌ ERROR during authentication: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }
}