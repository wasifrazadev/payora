package com.payora.backend.security.jwt;

import com.payora.backend.user.Role;

public record AuthenticatedUser(Integer id, String email, Role role) {}
