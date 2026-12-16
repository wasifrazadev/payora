package com.payora.backend.pin;

import java.time.Instant;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.pin.dto.ChangePinRequest;
import com.payora.backend.pin.dto.PinStatusDto;
import com.payora.backend.pin.dto.ResetPinRequest;
import com.payora.backend.pin.dto.SetPinRequest;
import com.payora.backend.user.User;
import com.payora.backend.user.UserRepository;

@Service
public class PinService {

    private final PinRepository pinRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PinHasher hasher;
    private final PinVerifier verifier;

    public PinService(
        PinRepository pinRepository, 
        UserRepository userRepository,
        PasswordEncoder passwordEncoder, 
        PinHasher hasher, 
        PinVerifier verifier
    ) {
        this.pinRepository = pinRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.hasher = hasher;
        this.verifier = verifier;
    }

    public PinStatusDto getStatus(Integer userId) {
        return pinRepository.findById(userId)
            .map(p -> new PinStatusDto(true, p.isLocked(Instant.now())))
            .orElse(new PinStatusDto(false, false));
    }

    public void setPin(Integer userId, SetPinRequest dto) {
        confirmPassword(userId, dto.password());
        rejectWeak(dto.pin());

        if (pinRepository.existsById(userId)) {
            throw new AppException(ErrorCode.PIN_ALREADY_SET);
        }

        pinRepository.save(UserPin.create(userId, hasher.hash(dto.pin())));
    }

    public void changePin(Integer userId, ChangePinRequest dto) {
        rejectWeak(dto.newPin());
        verifier.verify(userId, dto.currentPin());

        if (dto.currentPin().equals(dto.newPin())) {
            throw new AppException(ErrorCode.PIN_SAME_AS_OLD);
        }
        
        UserPin pin = pinRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.PIN_NOT_SET));

        pin.changePin(hasher.hash(dto.newPin()));
        pinRepository.save(pin);
    }

    public void resetPin(Integer userId, ResetPinRequest dto) {
        confirmPassword(userId, dto.password());
        rejectWeak(dto.newPin());

        String newHash = hasher.hash(dto.newPin());
        UserPin pin = pinRepository.findById(userId).orElse(null);

        if (pin == null) {
            pinRepository.save(UserPin.create(userId, newHash));
        } else {
            pin.changePin(newHash);
            pinRepository.save(pin);
        }
    }

    private void confirmPassword(Integer userId, String password) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new AppException(ErrorCode.VALIDATION_FAILED, "Current password is incorrect");
        }
    }

    /** Check if pin is weak */
    private void rejectWeak(String pin) {
        boolean allSame = pin.chars().distinct().count() == 1;
        boolean ascending = true;
        boolean descending = true;

        for (int i = 1; i < pin.length(); i++) {
            int diff = pin.charAt(i) - pin.charAt(i - 1);
            if (diff != 1) ascending = false;
            if (diff != -1) descending = false;
        }

        if (allSame || ascending || descending) {
            throw new AppException(ErrorCode.WEAK_PIN);
        }
    }
}