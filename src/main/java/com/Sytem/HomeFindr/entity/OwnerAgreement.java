package com.Sytem.HomeFindr.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "owner_agreements")
public class OwnerAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "user_id")
    private User owner;

    @Column(nullable = false)
    private Boolean acceptedTerms = false;

    private LocalDateTime acceptedAt;

    @Column(nullable = false)
    private String agreementVersion = "1.0";

    // Agreement details
    @Column(nullable = false)
    private Double commissionRate = 0.15; // 15%

    @Column(nullable = false)
    private Integer payoutDays = 14; // Payment within 14 days

    @Column(nullable = false)
    private String cancellationPolicy = "MODERATE"; // FLEXIBLE, MODERATE, STRICT

    // Default constructor
    public OwnerAgreement() {
    }

    // Constructor with owner
    public OwnerAgreement(User owner) {
        this.owner = owner;
        this.acceptedTerms = true;
        this.acceptedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getOwner() {
        return owner;
    }

    public void setOwner(User owner) {
        this.owner = owner;
    }

    public Boolean getAcceptedTerms() {
        return acceptedTerms;
    }

    public void setAcceptedTerms(Boolean acceptedTerms) {
        this.acceptedTerms = acceptedTerms;
        if (acceptedTerms && this.acceptedAt == null) {
            this.acceptedAt = LocalDateTime.now();
        }
    }

    public LocalDateTime getAcceptedAt() {
        return acceptedAt;
    }

    public void setAcceptedAt(LocalDateTime acceptedAt) {
        this.acceptedAt = acceptedAt;
    }

    public String getAgreementVersion() {
        return agreementVersion;
    }

    public void setAgreementVersion(String agreementVersion) {
        this.agreementVersion = agreementVersion;
    }

    public Double getCommissionRate() {
        return commissionRate;
    }

    public void setCommissionRate(Double commissionRate) {
        this.commissionRate = commissionRate;
    }

    public Integer getPayoutDays() {
        return payoutDays;
    }

    public void setPayoutDays(Integer payoutDays) {
        this.payoutDays = payoutDays;
    }

    public String getCancellationPolicy() {
        return cancellationPolicy;
    }

    public void setCancellationPolicy(String cancellationPolicy) {
        this.cancellationPolicy = cancellationPolicy;
    }
}