package com.payora.backend.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.payora.backend.auth.dto.AuthResponse;
import com.payora.backend.auth.dto.LoginRequest;
import com.payora.backend.auth.dto.RefreshTokenRequest;
import com.payora.backend.auth.dto.SignupRequest;
import com.payora.backend.common.JsonResponse;
import com.payora.backend.user.dto.UserResponseDto;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService s) {
        this.service = s;
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<UserResponseDto> signup(@Valid @RequestBody SignupRequest dto) {
        return JsonResponse.success(service.createUser(dto));
    }

    @PostMapping("/login")
    public JsonResponse<AuthResponse> login(@Valid @RequestBody LoginRequest dto) {
        return JsonResponse.success(service.loginUser(dto));
    }

    @PostMapping("/refresh")
    public JsonResponse<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest dto) {
        return JsonResponse.success("Token refreshed", service.refresh(dto));
    }
}
