package com.payora.backend.paymentrequest;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties(prefix = "app.payment")
public record PaymentProperties(
        @DefaultValue("30") @Min(1) @Max(1440) long expiryMinutes,
        @DefaultValue("1.00") @DecimalMin("0.01") BigDecimal minAmount,
        @DefaultValue("100000.00") @DecimalMin("0.01") BigDecimal maxAmount,
        @DefaultValue("http://localhost:3000/pay") @NotBlank String checkoutBaseUrl,
        @DefaultValue("false") boolean allowInsecureReturnUrls
) {
    public PaymentProperties {
        if (checkoutBaseUrl.endsWith("/")) {
            checkoutBaseUrl = checkoutBaseUrl.substring(0, checkoutBaseUrl.length() - 1);
        }
    }
}