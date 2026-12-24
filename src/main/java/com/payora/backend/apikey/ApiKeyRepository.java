package com.payora.backend.apikey;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    Optional<ApiKey> findByKeyHash(String keyHash);

    List<ApiKey> findByMerchantIdOrderByIdDesc(Long merchantId);

    Optional<ApiKey> findByIdAndMerchantId(Long id, Long merchantId);

    long countByMerchantIdAndStatus(Long merchantId, ApiKeyStatus status);

    /**
     * Writes last_used_at only if it is older than the threshold. A single conditional UPDATE,
     * so concurrent requests never conflict and most calls write nothing at all.
     */
    @Modifying
    @Transactional
    @Query("update ApiKey k set k.lastUsedAt = :now "
            + "where k.id = :id and (k.lastUsedAt is null or k.lastUsedAt < :threshold)")
    int touchLastUsed(@Param("id") Long id, @Param("now") Instant now, @Param("threshold") Instant threshold);
}