package com.payora.backend.wallet;

import java.security.SecureRandom;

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
    private final WalletProperties props;

    public WalletService(WalletRepository repository, WalletProperties props) {
        this.repository = repository;
        this.props = props;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Wallet createUserWallet(Integer userId) {
        return repository.save(Wallet.forUser(userId, generateWalletNumber(), props.currency()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Wallet createMerchantWallet(Long merchantId) {
        return repository.save(Wallet.forMerchant(merchantId, generateWalletNumber(), props.currency()));
    }

    @Transactional(readOnly = true)
    public WalletResponseDto getMyWallet(Integer userId) {
        Wallet wallet = repository.findByUserId(userId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

        return WalletResponseDto.from(wallet);
    }

    @Transactional(readOnly = true)
    public WalletResponseDto getMerchantWallet(Long merchantId) {
        return repository.findByMerchantId(merchantId)
                .map(WalletResponseDto::from)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Long getWalletId(Integer userId) {
        return repository.findIdByUserId(userId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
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