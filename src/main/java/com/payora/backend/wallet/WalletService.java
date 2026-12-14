package com.payora.backend.wallet;

import java.security.SecureRandom;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.wallet.dto.WalletResponseDto;

@Service
public class WalletService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final WalletRepository repository;
    private final String currency;

    public WalletService(WalletRepository repository, @Value("${app.wallet.currency:PKR}") String currency) {
        this.repository = repository;
        this.currency = currency;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Wallet createUserWallet(Integer userId) {
        return repository.save(Wallet.forUser(userId, generateWalletNumber(), currency));
    }

    @Transactional(readOnly = true)
    public WalletResponseDto getMyWallet(Integer userId) {
        Wallet wallet = repository.findByUserId(userId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND));

        return WalletResponseDto.from(wallet);
    }
    private String generateWalletNumber() {
        for (int attempt = 0; attempt < 5; attempt++) {
            String number = String.valueOf(RANDOM.nextLong(100_000_000_000L, 1_000_000_000_000L));
            if (!repository.existsByWalletNumber(number)) {
                return number;
            }
        }
        throw new IllegalStateException("Could not generate a unique wallet number");
    }
}