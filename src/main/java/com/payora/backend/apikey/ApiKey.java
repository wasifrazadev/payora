package com.payora.backend.apikey;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "api_keys")
public class ApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private Long merchantId;

    @Column(nullable = false, length = 50, updatable = false)
    private String name;

    @Column(name = "key_prefix", nullable = false, length = 20, updatable = false)
    private String keyPrefix;

    @Column(name = "last4", nullable = false, length = 4, updatable = false)
    private String last4;

    @Column(name = "key_hash", nullable = false, length = 64, updatable = false)
    private String keyHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApiKeyStatus status = ApiKeyStatus.ACTIVE;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ApiKey() {
    }

    public static ApiKey issue(Long merchantId, String name, ApiKeyCodec.GeneratedKey key) {
        ApiKey k = new ApiKey();
        k.merchantId = merchantId;
        k.name = name;
        k.keyPrefix = key.prefix();
        k.last4 = key.last4();
        k.keyHash = key.hash();
        return k;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /**
     * Revoking an already revoked key does nothing, so it is safe to call twice.
     */
    public void revoke() {
        if (status == ApiKeyStatus.ACTIVE) {
            status = ApiKeyStatus.REVOKED;
            revokedAt = Instant.now();
        }
    }

    public boolean isActive() {
        return status == ApiKeyStatus.ACTIVE;
    }

    /** What the dashboard shows instead of the key, e.g. payora_sk_AbCd...wxYz */
    public String masked() {
        return keyPrefix + "..." + last4;
    }

    public Long getId() {
        return id;
    }

    public Long getMerchantId() {
        return merchantId;
    }

    public String getName() {
        return name;
    }

    public ApiKeyStatus getStatus() {
        return status;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}