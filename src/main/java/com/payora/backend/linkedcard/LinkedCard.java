package com.payora.backend.linkedcard;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import jakarta.persistence.*;

@Entity
@Table(name = "linked_cards")
public class LinkedCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Integer userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private CardBrand brand;

    @Column(nullable = false, length = 4, updatable = false)
    private String last4;

    @Column(name = "expiry_month", nullable = false, updatable = false)
    private int expiryMonth;

    @Column(name = "expiry_year", nullable = false, updatable = false)
    private int expiryYear;

    @Column(name = "holder_name", nullable = false, length = 50, updatable = false)
    private String holderName;

    @Column(name = "gateway_token", nullable = false, length = 100, updatable = false)
    private String gatewayToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CardStatus status = CardStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LinkedCard() {
    }

    public static LinkedCard create(Integer userId, CardBrand brand, String last4,
            int expiryMonth, int expiryYear, String holderName, String gatewayToken) {
        LinkedCard c = new LinkedCard();
        c.userId = userId;
        c.brand = brand;
        c.last4 = last4;
        c.expiryMonth = expiryMonth;
        c.expiryYear = expiryYear;
        c.holderName = holderName;
        c.gatewayToken = gatewayToken;
        return c;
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

    public void remove() {
        this.status = CardStatus.REMOVED;
    }

    public boolean isExpired() {
        return YearMonth.of(expiryYear, expiryMonth).isBefore(YearMonth.now(ZoneOffset.UTC));
    }

    public Long getId() {
        return id;
    }

    public Integer getUserId() {
        return userId;
    }

    public CardBrand getBrand() {
        return brand;
    }

    public String getLast4() {
        return last4;
    }

    public int getExpiryMonth() {
        return expiryMonth;
    }

    public int getExpiryYear() {
        return expiryYear;
    }

    public String getHolderName() {
        return holderName;
    }

    public String getGatewayToken() {
        return gatewayToken;
    }

    public CardStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}