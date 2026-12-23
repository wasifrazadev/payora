package com.payora.backend.wallet;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByUserId(Integer userId);

    Optional<Wallet> findByMerchantId(Long merchantId);

    Optional<Wallet> findBySystemCode(String systemCode);

    boolean existsByWalletNumber(String walletNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.id in :ids order by w.id")
    List<Wallet> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);

    @Query("select w.id from Wallet w where w.userId = :userId")
    Optional<Long> findIdByUserId(@Param("userId") Integer userId);

    @Query("select w.id from Wallet w where w.merchantId = :merchantId")
    Optional<Long> findIdByMerchantId(@Param("merchantId") Long merchantId);

    @Query("select w.id from Wallet w where w.systemCode = :code")
    Optional<Long> findIdBySystemCode(@Param("code") String code);
}