package com.payora.backend.apikey.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CreateApiKeyRequest(

        @NotBlank(message = "Key name must be 3-50 characters: letters, numbers, spaces or . _ ' -")
        @Pattern(regexp = "^[\\p{L}\\p{N} ._'\\-]{3,50}$",
                 message = "Key name must be 3-50 characters: letters, numbers, spaces or . _ ' -")
        String name,

        @NotBlank(message = "PIN must be exactly 6 digits")
        @Pattern(regexp = "^\\d{6}$", message = "PIN must be exactly 6 digits")
        String pin
) {
    @Override
    public String toString() {
        return "CreateApiKeyRequest[****]";
    }
}