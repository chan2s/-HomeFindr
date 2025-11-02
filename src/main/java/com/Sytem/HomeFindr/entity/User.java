package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fullName; // ✅ Added this field
    private String email;
    private String password;
    private String licenseImage;
    private boolean enabled;

    @Enumerated(EnumType.STRING)
    private Role role;
}