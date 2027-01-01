package com.payora.backend.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByCreatedByAndIdempotencyKey(Integer createdBy, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Transaction t where t.id = :id")
    Optional<Transaction> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select sum(t.amount) from Transaction t
        where t.createdBy = :userId and t.type in :types
        and t.status in :statuses and t.createdAt >= :since
    """)
    BigDecimal sumAmountSince(
        @Param("userId") Integer userId,
        @Param("types") Collection<TransactionType> types,
        @Param("statuses") Collection<TransactionStatus> statuses,
        @Param("since") Instant since
    );

    @Query("""
        select sum(t.amount) from Transaction t
        where t.virtualCardId = :cardId and t.status in :statuses and t.createdAt >= :since
    """)
    BigDecimal sumByVirtualCardSince(
        @Param("cardId") Long cardId,
        @Param("statuses") Collection<TransactionStatus> statuses,
        @Param("since") Instant since
    );
    Page<Transaction> findByVirtualCardId(Long virtualCardId, Pageable pageable);
}