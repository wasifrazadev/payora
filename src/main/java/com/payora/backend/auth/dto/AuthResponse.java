package com.payora.backend.auth.dto;

import com.payora.backend.user.dto.UserResponseDto;

public record AuthResponse(
        UserResponseDto user,
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn
) {}
