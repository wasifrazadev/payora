package com.payora.backend.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(

        @NotBlank (message = "Current password is required")
        @Size (max = 64, message = "Current password is too long")
        String currentPassword,

        @NotBlank(message = "New password must be between 8 and 64 characters")
        @Size(min = 8, max = 64, message = "New password must be between 8 and 64 characters")
        String newPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordRequest[****]";
    }
}
