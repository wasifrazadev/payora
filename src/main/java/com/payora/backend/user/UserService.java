package com.payora.backend.user;

import org.springframework.stereotype.Service;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.user.dto.UserResponseDto;

@Service
public class UserService {

        private final UserRepository repository;

        public UserService(UserRepository r) {
                this.repository = r;
        }

        public UserResponseDto getById(Integer id) {
                return repository.findById(id)
                        .map(UserResponseDto::from)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        }
}
