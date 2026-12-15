package com.payora.backend.user;

import org.springframework.stereotype.Component;

import com.payora.backend.storage.FileUrlResolver;
import com.payora.backend.user.dto.UserLookupDto;
import com.payora.backend.user.dto.UserResponseDto;

@Component
public class UserMapper {

    private final FileUrlResolver urls;

    public UserMapper(FileUrlResolver urls) {
        this.urls = urls;
    }

    public UserResponseDto toDto(User user) {
        return new UserResponseDto(
                user.getId(),
                user.getRole(),
                user.getFullname(),
                user.getUsername(),
                user.getEmail(),
                urls.toUrl(user.getAvatar()),
                user.getCreatedAt());
    }

    public UserLookupDto toLookupDto(User user) {
        return new UserLookupDto(
            user.getUsername(), 
            user.getFullname(), 
            urls.toUrl(user.getAvatar())
        );
    }
}
