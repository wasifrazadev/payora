package com.payora.backend.merchant;

import java.time.Instant;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

import jakarta.persistence.*;

@Entity
@Table(name = "merchants")
public class Merchant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Integer ownerId;

    @Column(name = "business_name", nullable = false, length = 100, updatable = false)
    private String businessName;

    @Column(name = "support_email", nullable = false, length = 254)
    private String supportEmail;

    @Column(name = "website_url", length = 255)
    private String websiteUrl;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MerchantStatus status;

    @Column(name = "status_reason", length = 255)
    private String statusReason;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Merchant() {
    }

    public static Merchant apply(Integer ownerId, String businessName, String supportEmail,
            String websiteUrl, String description) {
        Merchant m = new Merchant();
        m.ownerId = ownerId;
        m.businessName = businessName;
        m.supportEmail = supportEmail;
        m.websiteUrl = websiteUrl;
        m.description = description;
        m.status = MerchantStatus.PENDING;
        return m;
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

    // ---------------- state machine ----------------

    public void approve() {
        require(status == MerchantStatus.PENDING, "Only a pending application can be approved");
        status = MerchantStatus.ACTIVE;
        approvedAt = Instant.now();
        statusReason = null;
    }

    public void reject(String reason) {
        require(status == MerchantStatus.PENDING, "Only a pending application can be rejected");
        status = MerchantStatus.REJECTED;
        statusReason = clip(reason);
    }

    public void suspend(String reason) {
        require(status == MerchantStatus.ACTIVE, "Only an active merchant can be suspended");
        status = MerchantStatus.SUSPENDED;
        statusReason = clip(reason);
    }

    public void reactivate() {
        require(status == MerchantStatus.SUSPENDED, "Only a suspended merchant can be reactivated");
        status = MerchantStatus.ACTIVE;
        statusReason = null;
    }

    public void resubmit() {
        require(status == MerchantStatus.REJECTED, "Only a rejected application can be resubmitted");
        status = MerchantStatus.PENDING;
        statusReason = null;
    }

    public void updateProfile(String supportEmail, String websiteUrl, String description) {
        this.supportEmail = supportEmail;
        this.websiteUrl = websiteUrl;
        this.description = description;
    }

    public boolean isActive() {
        return status == MerchantStatus.ACTIVE;
    }

    private void require(boolean allowed, String message) {
        if (!allowed) {
            throw new AppException(ErrorCode.INVALID_MERCHANT_STATE, message);
        }
    }

    private String clip(String text) {
        if (text == null)
            return null;
        String trimmed = text.trim();
        return trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed;
    }

    public Long getId() {
        return id;
    }

    public Integer getOwnerId() {
        return ownerId;
    }

    public String getBusinessName() {
        return businessName;
    }

    public String getSupportEmail() {
        return supportEmail;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public String getDescription() {
        return description;
    }

    public MerchantStatus getStatus() {
        return status;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}