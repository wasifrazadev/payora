package com.payora.backend.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record SignupRequest(
    @NotEmpty 
    @Size(min = 3, max = 50, message = "Full name must be between 3 and 50 characters") 
    String fullname,

    @Email 
    @NotEmpty 
    String email,

    @NotEmpty 
    @Size(min = 8, max = 64, message = "Password must be between 8 and 64 characters") 
    String password
) {

}
