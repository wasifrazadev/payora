package com.payora.backend.user.dto;

import java.time.Instant;

import com.payora.backend.user.Role;
import com.payora.backend.user.User;

public record UserResponseDto(
        Integer id,
        Role role,
        String fullname,
        String email,
        String avatar,
        Instant createdAt
) {
    public static UserResponseDto from(User user) {
        return new UserResponseDto(
                user.getId(),
                user.getRole(),
                user.getFullname(),
                user.getEmail(),
                user.getAvatar(),
                user.getCreatedAt());
    }
}
