package com.payora.backend.pin;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "user_pins")
public class UserPin {

    @Id
    @Column(name = "user_id")
    private Integer userId;

    @Column(name = "pin_hash", nullable = false, length = 100)
    private String pinHash;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserPin() {}

    public static UserPin create(Integer userId, String pinHash) {
        UserPin p = new UserPin();
        p.userId = userId;
        p.pinHash = pinHash;
        return p;
    }

    @PrePersist
    void onCreate() { 
        createdAt = Instant.now(); 
        updatedAt = createdAt; 
    }

    @PreUpdate
    void onUpdate() { 
        updatedAt = Instant.now(); 
    }

    public void changePin(String newHash) {
        this.pinHash = newHash;
        this.failedAttempts = 0;
        this.lockedUntil = null;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public void registerFailure(int maxAttempts, Duration lockFor, Instant now) {
        failedAttempts++;
        if (failedAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockFor);
            failedAttempts = 0;
        }
    }

    public void registerSuccess() {
        failedAttempts = 0;
        lockedUntil = null;
    }

    public String getPinHash() { 
        return pinHash; 
    }

    public int getFailedAttempts() { 
        return failedAttempts; 
    }
    
    public Instant getLockedUntil() { 
        return lockedUntil; 
    }
}