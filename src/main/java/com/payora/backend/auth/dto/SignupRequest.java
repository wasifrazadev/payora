package com.payora.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
    @NotEmpty 
    @Size(min = 3, max = 50, message = "Full name must be between 3 and 50 characters") 
    String fullname,

    @NotEmpty 
    @Size(min = 3, max = 20, message = "User name must be between 3 and 20 characters") 
    @Pattern(
        regexp = "^[a-zA-Z][a-zA-Z0-9_.]{3,20}$",
        message = "Username can only contain letters, numbers, dots and underscores, and must start with a letter"
    )
    String username,

    @Email 
    @NotEmpty 
    String email,

    @NotEmpty 
    @Size(min = 8, max = 64, message = "Password must be between 8 and 64 characters") 
    String password
) {
    @Override
    public String toString() {
        return "SignupRequest[****]";
    }
}
