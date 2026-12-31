package com.payora.backend.webhook;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "webhook_endpoints")
public class WebhookEndpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private Long merchantId;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(name = "secret_encrypted", nullable = false, length = 255)
    private String secretEncrypted;

    @Column(name = "secret_last4", nullable = false, length = 4)
    private String secretLast4;

    @Column(nullable = false)
    private boolean enabled = true;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WebhookEndpoint() {
    }

    /**
     * The additional authenticated data for this row's secret (see SecretCipher).
     */
    public static String aad(Long merchantId) {
        return "webhook-endpoint:" + merchantId;
    }

    public static WebhookEndpoint create(Long merchantId, String url, String secretEncrypted, String secretLast4) {
        WebhookEndpoint e = new WebhookEndpoint();
        e.merchantId = merchantId;
        e.url = url;
        e.secretEncrypted = secretEncrypted;
        e.secretLast4 = secretLast4;
        return e;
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

    public void update(String url, boolean enabled) {
        this.url = url;
        this.enabled = enabled;
    }

    public void replaceSecret(String secretEncrypted, String secretLast4) {
        this.secretEncrypted = secretEncrypted;
        this.secretLast4 = secretLast4;
    }

    public Long getMerchantId() {
        return merchantId;
    }

    public String getUrl() {
        return url;
    }

    public String getSecretEncrypted() {
        return secretEncrypted;
    }

    public String getSecretLast4() {
        return secretLast4;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}