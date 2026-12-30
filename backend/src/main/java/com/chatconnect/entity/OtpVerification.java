package com.chatconnect.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Stores BCrypt-hashed 6-digit OTP challenges for password recovery and
 * mobile number updates. Never stores raw OTP codes.
 */
@Entity
@Table(name = "otp_verifications")
public class OtpVerification {

    public static final String PURPOSE_PASSWORD_RESET = "PASSWORD_RESET";
    public static final String PURPOSE_MOBILE_UPDATE = "MOBILE_UPDATE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 32)
    private String purpose;

    @Column(nullable = false, length = 150)
    private String target;

    @Column(name = "otp_hash", nullable = false, length = 100)
    private String otpHash;

    @Column(nullable = false)
    private int attempts = 0;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 5;

    @Column(nullable = false)
    private boolean used = false;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public OtpVerification() {
    }

    public OtpVerification(Long userId, String purpose, String target, String otpHash, Instant expiresAt) {
        this.userId = userId;
        this.purpose = purpose;
        this.target = target;
        this.otpHash = otpHash;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getPurpose() { return purpose; }
    public String getTarget() { return target; }
    public String getOtpHash() { return otpHash; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public boolean isUsed() { return used; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }

    public void incrementAttempts() { this.attempts += 1; }
    public void setUsed(boolean used) { this.used = used; }
}
