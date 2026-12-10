package com.payora.backend.user.dto;

import java.time.Instant;

import com.payora.backend.user.Role;

public record UserResponseDto(
        Integer id,
        Role role,
        String fullname,
        String username,
        String email,
        String avatar,
        Instant createdAt
) {}
