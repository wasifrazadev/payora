package com.payora.backend.pin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPinRequest(
        @NotBlank(message = "Password is required")
        @Size(max = 64, message = "Password is too long")
        String password,

        @NotBlank(message = "PIN must be exactly 6 digits")
        @Pattern(regexp = "^\\d{6}$", message = "PIN must be exactly 6 digits")
        String newPin
) {
    @Override
    public String toString() {
        return "ResetPinRequest[****]";
    }
}