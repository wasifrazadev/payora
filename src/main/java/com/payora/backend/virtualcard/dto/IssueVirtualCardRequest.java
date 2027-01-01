package com.payora.backend.virtualcard.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record IssueVirtualCardRequest(

        @Size(max = 30, message = "Label can be at most 30 characters")
        @Pattern(regexp = "^[\\p{L}\\p{N} ._'\\-]*$", message = "Label can only contain letters, numbers, spaces and . _ ' -")
        String label,

        @DecimalMin(value = "1.00", message = "Per-payment limit must be at least 1.00")
        @Digits(integer = 17, fraction = 2, message = "Limits can have at most 2 decimal places")
        BigDecimal perTransactionLimit,        // optional: the default is used when it is missing

        @DecimalMin(value = "1.00", message = "Daily limit must be at least 1.00")
        @Digits(integer = 17, fraction = 2, message = "Limits can have at most 2 decimal places")
        BigDecimal dailyLimit,                 // optional

        @NotBlank(message = "PIN must be exactly 6 digits")
        @Pattern(regexp = "^\\d{6}$", message = "PIN must be exactly 6 digits")
        String pin
) {
    @Override
    public String toString() {
        return "IssueVirtualCardRequest[****]";
    }
}