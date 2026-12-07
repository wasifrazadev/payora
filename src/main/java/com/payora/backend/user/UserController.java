package com.payora.backend.user;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.user.dto.LoginRequest;
import com.payora.backend.user.dto.SignupRequest;
import com.payora.backend.user.dto.UserResponseDto;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
@CrossOrigin(origins = "*")
public class UserController {

    private final UserService service;

    public UserController(UserService u) {
        this.service = u;
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<UserResponseDto> signup(@Valid @RequestBody SignupRequest dto) {

        UserResponseDto user = service.createUser(dto);

        return JsonResponse.success(user);
    }

    @PostMapping("/login")
    public JsonResponse<UserResponseDto> login(@Valid @RequestBody LoginRequest dto) {

        UserResponseDto user = service.loginUser(dto);

        return JsonResponse.success(user);
    }
}
