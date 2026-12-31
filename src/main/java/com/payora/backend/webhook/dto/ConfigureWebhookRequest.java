package com.payora.backend.webhook.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ConfigureWebhookRequest(

        @NotBlank(message = "Webhook URL is required")
        @Size(max = 500, message = "Webhook URL is too long")
        String url,

        Boolean enabled,         // optional: true when left out

        @NotBlank(message = "PIN must be exactly 6 digits")
        @Pattern(regexp = "^\\d{6}$", message = "PIN must be exactly 6 digits")
        String pin
) {
    @Override
    public String toString() {
        return "ConfigureWebhookRequest[****]";
    }
}