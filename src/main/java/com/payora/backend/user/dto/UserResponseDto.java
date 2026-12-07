package com.payora.backend.user.dto;

import java.time.Instant;

public record UserResponseDto(
    Integer id,
    String fullname,
    String email,
    String avatar,
    Instant createdAt
) {}
