package com.Sytem.HomeFindr.repository;

import java.util.List;
import com.Sytem.HomeFindr.entity.Role;
import com.Sytem.HomeFindr.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    List<User> findByRole(Role role);

    boolean existsByEmail(String email);
}
