package com.payora.backend.merchant.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterMerchantRequest(

        @NotBlank(message = "Business name must be 3-100 characters: letters, numbers, spaces or . , & ' -")
        @Pattern(regexp = "^[\\p{L}\\p{N}][\\p{L}\\p{N} .,&'\\-]{2,99}$",
                 message = "Business name must be 3-100 characters: letters, numbers, spaces or . , & ' -")
        String businessName,

        @NotBlank(message = "Please provide a valid support email address")
        @Email(message = "Please provide a valid support email address")
        @Size(max = 254, message = "Please provide a valid support email address")
        String supportEmail,

        @Size(max = 255, message = "Website must be a valid http(s) URL")
        @Pattern(regexp = "^https?://\\S+$", message = "Website must be a valid http(s) URL")
        String websiteUrl,

        @Size(max = 500, message = "Description can be at most 500 characters")
        String description
) {}