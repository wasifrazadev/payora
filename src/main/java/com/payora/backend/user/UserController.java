package com.payora.backend.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.user.dto.UserResponseDto;

@RestController
@RequestMapping("/api/v1/user")
public class UserController {

    private final UserService service;

    public UserController(UserService u) {
        this.service = u;
    }

    @GetMapping("/me")
    public JsonResponse<UserResponseDto> me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return JsonResponse.success(service.getById(principal.id()));
    }
}
