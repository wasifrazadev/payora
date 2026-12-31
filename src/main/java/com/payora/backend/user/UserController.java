package com.payora.backend.user;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.user.dto.ChangePasswordRequest;
import com.payora.backend.user.dto.UpdateProfileRequest;
import com.payora.backend.user.dto.UserLookupDto;
import com.payora.backend.user.dto.UserResponseDto;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService service;

    public UserController(UserService u) {
        this.service = u;
    }

    @GetMapping("/me")
    public JsonResponse<UserResponseDto> me(@AuthenticationPrincipal AuthenticatedUser usr) {
        return JsonResponse.success(service.getById(usr.id()));
    }

    @PutMapping(value = "/me", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JsonResponse<UserResponseDto> updateProfile(
            @AuthenticationPrincipal AuthenticatedUser usr,
            @Valid @ModelAttribute UpdateProfileRequest dto) {
        return JsonResponse.success("Profile updated successfully", service.updateProfile(usr.id(), dto));
    }

    @PatchMapping("/me/password")
    public JsonResponse<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedUser usr,
            @Valid @RequestBody ChangePasswordRequest dto) {
        service.changePassword(usr.id(), dto);
        return JsonResponse.success("Password changed successfully", null);
    }

    @GetMapping("/lookup")
    public JsonResponse<UserLookupDto> lookup(@RequestParam String username) {
        return JsonResponse.success(service.lookupByUsername(username));
    }
}
