package com.payora.backend.user;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.InputNormalizer;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.storage.FileCategory;
import com.payora.backend.storage.FileStorageService;
import com.payora.backend.storage.StoredFile;
import com.payora.backend.user.dto.ChangePasswordRequest;
import com.payora.backend.user.dto.UpdateProfileRequest;
import com.payora.backend.user.dto.UserLookupDto;
import com.payora.backend.user.dto.UserResponseDto;

@Service
public class UserService {

        private final UserRepository repository;
        private final PasswordEncoder encoder;
        private final FileStorageService fileStorage;
        private final UserMapper mapper;

        public UserService(UserRepository repo, PasswordEncoder encoder, FileStorageService fst, UserMapper map) {
                this.repository = repo;
                this.encoder = encoder;
                this.fileStorage = fst;
                this.mapper = map;
        }

        private User findUser(Integer id) {
                return repository.findById(id)
                                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        }

        @Transactional(readOnly = true)
        public Optional<Integer> findIdByUsername(String username) {
        return repository.findByUsername(InputNormalizer.username(username)).map(User::getId);
        }

        public UserResponseDto getById(Integer id) {
                return mapper.toDto(findUser(id));
        }

        public UserResponseDto updateProfile(Integer id, UpdateProfileRequest dto) {
                User user = findUser(id);
                user.setFullname(dto.fullname().trim());

                StoredFile newFile = null;
                String oldAvatar = null;

                if (dto.file() != null && !dto.file().isEmpty()) {
                        newFile = fileStorage.save(dto.file(), FileCategory.AVATAR);
                        oldAvatar = user.getAvatar();
                        user.setAvatar(newFile.path());
                }

                User saved;
                try {
                        saved = repository.save(user);
                } catch (RuntimeException e) {
                        if (newFile != null) {
                                fileStorage.delete(newFile.path());
                        }
                        throw e;
                }

                fileStorage.delete(oldAvatar);
                return mapper.toDto(saved);
        }

        public void changePassword(Integer id, ChangePasswordRequest dto) {
                User user = findUser(id);

                if (!encoder.matches(dto.currentPassword(), user.getPassword())) {
                        throw new AppException(ErrorCode.VALIDATION_FAILED, "Current password is incorrect");
                }

                if (dto.currentPassword().equals(dto.newPassword())) {
                        throw new AppException(ErrorCode.VALIDATION_FAILED, "New password must be different from the current password");
                }

                user.setPassword(encoder.encode(dto.newPassword()));
                repository.save(user);
        }

        public UserLookupDto lookupByUsername(String username) {
                                
                return repository.findByUsername(InputNormalizer.username(username))
                        .map(mapper::toLookupDto)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        }

        @Transactional(readOnly = true)
        public Map<Integer, UserLookupDto> findSummariesByIds(Collection<Integer> ids) {
                if (ids.isEmpty()) {
                        return Map.of();
                }
                return repository.findAllById(ids).stream()
                        .collect(Collectors.toMap(User::getId, mapper::toLookupDto));
        }
}
