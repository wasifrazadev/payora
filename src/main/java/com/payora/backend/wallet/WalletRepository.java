package com.payora.backend.wallet;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByUserId(Integer userId);

    Optional<Wallet> findBySystemCode(String systemCode);

    boolean existsByWalletNumber(String walletNumber);
}