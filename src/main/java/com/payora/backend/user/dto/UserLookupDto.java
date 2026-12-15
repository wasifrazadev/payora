package com.payora.backend.user.dto;

public record UserLookupDto(
    String username, 
    String fullname, 
    String avatar
) {
    
}
