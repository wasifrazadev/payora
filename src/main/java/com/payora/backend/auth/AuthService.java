package com.payora.backend.auth;

import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.auth.dto.AuthResponse;
import com.payora.backend.auth.dto.LoginRequest;
import com.payora.backend.auth.dto.RefreshTokenRequest;
import com.payora.backend.auth.dto.SignupRequest;
import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.security.jwt.JwtService;
import com.payora.backend.security.jwt.TokenType;
import com.payora.backend.user.User;
import com.payora.backend.user.UserMapper;
import com.payora.backend.user.UserRepository;
import com.payora.backend.user.dto.UserResponseDto;
import com.payora.backend.wallet.WalletService;

@Service
public class AuthService {

    private final UserRepository repository;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    private final UserMapper mapper;
    private final WalletService walletService;

    public AuthService(
        UserRepository repo, 
        PasswordEncoder enc, 
        JwtService jwt, 
        UserMapper map,
        WalletService walletService
    ) {
        this.repository = repo;
        this.encoder = enc;
        this.jwtService = jwt;
        this.mapper = map;
        this.walletService = walletService;
    }

    private static final Set<String> RESERVED_USERNAMES = Set.of(
            "admin", "administrator", "root", "support", "system", "payora",
            "help", "official", "staff", "security", "wallet", "gateway", "null", "undefined");

    @Transactional
    public UserResponseDto createUser(SignupRequest dto) {

        String email = dto.email().trim().toLowerCase();
        String username = dto.username().trim().toLowerCase();

        if (repository.existsByEmail(email)) {
            throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }

        if (RESERVED_USERNAMES.contains(username) || repository.existsByUsername(username)) {
            throw new AppException(ErrorCode.USERNAME_TAKEN);
        }

        User user = new User(dto.fullname(), username, email, encoder.encode(dto.password()));

        User savedUser = repository.save(user);

        walletService.createUserWallet(savedUser.getId());

        return mapper.toDto(savedUser);
    }

    public AuthResponse loginUser(LoginRequest dto) {

        String email = dto.email().trim().toLowerCase();

        User user = repository.findByEmail(email)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CREDENTIALS));

        if (!encoder.matches(
                dto.password(),
                user.getPassword())) {
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }

        return issueTokens(user, null);
    }

    public AuthResponse refresh(RefreshTokenRequest dto) {
        AuthenticatedUser principal = jwtService.verify(dto.refreshToken(), TokenType.REFRESH);

        User user = repository.findById(principal.id())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_TOKEN));

        return issueTokens(user, dto.refreshToken());
    }

    private AuthResponse issueTokens(User user, String existingRefreshToken) {
        String refreshToken = (existingRefreshToken != null)
                ? existingRefreshToken
                : jwtService.generateRefreshToken(user);

        return new AuthResponse(
                mapper.toDto(user),
                jwtService.generateAccessToken(user),
                refreshToken,
                "Bearer",
                jwtService.accessTokenTtlSeconds());
    }
}
