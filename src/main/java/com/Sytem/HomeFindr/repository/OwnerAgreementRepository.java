package com.Sytem.HomeFindr.repository;

import com.Sytem.HomeFindr.entity.OwnerAgreement;
import com.Sytem.HomeFindr.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OwnerAgreementRepository extends JpaRepository<OwnerAgreement, Long> {
    Optional<OwnerAgreement> findByOwner(User owner);

    Optional<OwnerAgreement> findByOwnerId(Long ownerId);

    boolean existsByOwner(User owner);
}