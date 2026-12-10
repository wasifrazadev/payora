package com.payora.backend.user.dto;

import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(

        @NotBlank (message = "Full name must be between 3 and 50 characters")
        @Size (min = 3, max = 50, message = "Full name must be between 3 and 50 characters")
        String fullname,

        MultipartFile file
) {}
