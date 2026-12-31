package com.payora.backend.webhook.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PinConfirmation(

        @NotBlank(message = "PIN must be exactly 6 digits")
        @Pattern(regexp = "^\\d{6}$", message = "PIN must be exactly 6 digits")
        String pin
) {
    @Override
    public String toString() {
        return "PinConfirmation[****]";
    }
}