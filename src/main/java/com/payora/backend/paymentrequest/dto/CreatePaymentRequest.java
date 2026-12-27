package com.payora.backend.paymentrequest.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreatePaymentRequest(

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "Amount can have at most 2 decimal places")
        BigDecimal amount,

        @Pattern(regexp = "^[A-Za-z0-9_.:/#-]{1,100}$",
                 message = "Order id can have at most 100 characters: letters, numbers or _ . : / # -")
        String orderId,

        @NotBlank(message = "Description is required (up to 255 characters)")
        @Size(max = 255, message = "Description is required (up to 255 characters)")
        String description,

        @Size(max = 500, message = "Return URL is too long")
        String returnUrl
) {}