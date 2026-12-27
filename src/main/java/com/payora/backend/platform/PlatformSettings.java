package com.payora.backend.platform;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "platform_settings")
public class PlatformSettings {

    @Id
    private Integer id;

    @Column(name = "payment_fee_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal paymentFeePercent;

    @Column(name = "payment_fee_fixed", nullable = false, precision = 19, scale = 2)
    private BigDecimal paymentFeeFixed;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected PlatformSettings() {
    }

    public BigDecimal getPaymentFeePercent() {
        return paymentFeePercent;
    }

    public BigDecimal getPaymentFeeFixed() {
        return paymentFeeFixed;
    }
}