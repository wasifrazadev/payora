package com.payora.backend.virtualcard.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record UpdateLimitsRequest(

        @NotNull(message = "Per-payment limit is required")
        @DecimalMin(value = "1.00", message = "Per-payment limit must be at least 1.00")
        @Digits(integer = 17, fraction = 2, message = "Limits can have at most 2 decimal places")
        BigDecimal perTransactionLimit,

        @NotNull(message = "Daily limit is required")
        @DecimalMin(value = "1.00", message = "Daily limit must be at least 1.00")
        @Digits(integer = 17, fraction = 2, message = "Limits can have at most 2 decimal places")
        BigDecimal dailyLimit,

        @NotBlank(message = "PIN must be exactly 6 digits")
        @Pattern(regexp = "^\\d{6}$", message = "PIN must be exactly 6 digits")
        String pin
) {
    @Override
    public String toString() {
        return "UpdateLimitsRequest[****]";
    }
}