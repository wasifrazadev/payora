package com.payora.backend.pin;

import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

@Service
public class PinVerifier {

    private final PinRepository pinRepository;
    private final PinHasher hasher;
    private final PinProperties props;

    public PinVerifier(PinRepository pinRepository, PinHasher hasher, PinProperties props) {
        this.pinRepository = pinRepository;
        this.hasher = hasher;
        this.props = props;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = AppException.class)
    public void verify(Integer userId, String pin) {
        UserPin userPin = pinRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new AppException(ErrorCode.PIN_NOT_SET));

        Instant now = Instant.now();

        if (userPin.isLocked(now)) {
            throw lockedError(userPin, now);
        }

        if (hasher.matches(pin, userPin.getPinHash())) {
            userPin.registerSuccess();
            return;
        }

        userPin.registerFailure(props.maxAttempts(), Duration.ofMinutes(props.lockMinutes()), now);

        if (userPin.isLocked(now)) {
            throw lockedError(userPin, now);
        }
        int remaining = props.maxAttempts() - userPin.getFailedAttempts();
        throw new AppException(ErrorCode.INVALID_PIN,
                "Incorrect PIN. " + remaining + (remaining == 1 ? " attempt" : " attempts") + " remaining");
    }

    private AppException lockedError(UserPin pin, Instant now) {
        long minutes = Duration.between(now, pin.getLockedUntil()).plusSeconds(59).toMinutes();
        return new AppException(ErrorCode.PIN_LOCKED,
                "Too many incorrect attempts. Try again in " + minutes + (minutes == 1 ? " minute" : " minutes"));
    }
}