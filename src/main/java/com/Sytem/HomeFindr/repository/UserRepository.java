package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.Role;
import com.Sytem.HomeFindr.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    // Find user by email
    Optional<User> findByEmail(String email);

    // Find users by role
    List<User> findByRole(Role role);

    // Check if email exists
    boolean existsByEmail(String email);

    // Find enabled users
    List<User> findByEnabledTrue();

    // Find disabled users
    List<User> findByEnabledFalse();

    // Count users by role
    long countByRole(Role role);

    // Search users by name or email
    @Query("SELECT u FROM User u WHERE LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    List<User> findByFullNameContainingIgnoreCaseOrEmailContainingIgnoreCase(@Param("keyword") String keyword1,
            @Param("keyword") String keyword2);

    // Find users by full name containing (case insensitive)
    List<User> findByFullNameContainingIgnoreCase(String fullName);

    // Find users by email containing (case insensitive)
    List<User> findByEmailContainingIgnoreCase(String email);

    // Check if user exists by ID
    boolean existsById(Long id);
}