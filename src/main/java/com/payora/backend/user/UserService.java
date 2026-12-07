package com.payora.backend.user;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.user.dto.LoginRequest;
import com.payora.backend.user.dto.SignupRequest;
import com.payora.backend.user.dto.UserResponseDto;

@Service
public class UserService {

        private final UserRepository repository;
        private final PasswordEncoder encoder;

        public UserService(UserRepository r, PasswordEncoder e) {
                this.repository = r;
                this.encoder = e;
        }

        public UserResponseDto createUser(SignupRequest dto) {

                String email = dto.email().trim().toLowerCase();

                if (repository.findByEmail(email).isPresent()) {
                        throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
                }

                String hashedPassword = encoder.encode(dto.password());

                User user = new User(
                                dto.fullname(),
                                email,
                                hashedPassword);

                User savedUser = repository.save(user);

                return new UserResponseDto(
                                savedUser.getId(),
                                savedUser.getFullname(),
                                savedUser.getEmail(),
                                savedUser.getAvatar(),
                                savedUser.getCreatedAt());
        }

    public UserResponseDto loginUser(LoginRequest dto) {

        String email = dto.email().trim().toLowerCase();

        User user = repository.findByEmail(email)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CREDENTIALS));

        if (!encoder.matches(
                dto.password(),
                user.getPassword())) {
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }

        return new UserResponseDto(
                user.getId(),
                user.getFullname(),
                user.getEmail(),
                user.getAvatar(),
                user.getCreatedAt());
    }
}
