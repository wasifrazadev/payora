package com.payora.backend.paymentrequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;

public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, Long> {

        Optional<PaymentRequest> findByReference(String reference);

        Optional<PaymentRequest> findByReferenceAndMerchantId(String reference, Long merchantId);

        Optional<PaymentRequest> findByMerchantIdAndIdempotencyKey(Long merchantId, String idempotencyKey);

        Optional<PaymentRequest> findByTransactionId(Long transactionId);

        Page<PaymentRequest> findByMerchantId(Long merchantId, Pageable pageable);

        Page<PaymentRequest> findByMerchantIdAndStatus(Long merchantId, PaymentStatus status, Pageable pageable);

        /**
         * SELECT ... FOR UPDATE. Every state change of a payment goes through this lock
         * first.
         */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from PaymentRequest p where p.reference = :reference")
        Optional<PaymentRequest> findByReferenceForUpdate(@Param("reference") String reference);

        /** Writes EXPIRED for every unpaid payment whose time is up. */
        @Modifying
        @Transactional
        @Query("update PaymentRequest p set p.status = com.payora.backend.paymentrequest.PaymentStatus.EXPIRED, "
                        + "p.updatedAt = :now where p.status = com.payora.backend.paymentrequest.PaymentStatus.CREATED "
                        + "and p.expiresAt <= :now")
        int expireStale(@Param("now") Instant now);

        /**
         * Same, for one order id: frees the order id before a merchant creates a new
         * payment for it.
         */
        @Modifying
        @Transactional
        @Query("update PaymentRequest p set p.status = com.payora.backend.paymentrequest.PaymentStatus.EXPIRED, "
                        + "p.updatedAt = :now where p.merchantId = :merchantId and p.orderId = :orderId "
                        + "and p.status = com.payora.backend.paymentrequest.PaymentStatus.CREATED and p.expiresAt <= :now")
        int expireStaleForOrder(@Param("merchantId") Long merchantId, @Param("orderId") String orderId,
                        @Param("now") Instant now);

        @Query("select p.reference from PaymentRequest p "
                        + "where p.status = com.payora.backend.paymentrequest.PaymentStatus.CREATED and p.expiresAt <= :now "
                        + "order by p.expiresAt")
        List<String> findStaleReferences(@Param("now") Instant now, Pageable pageable);

        @Query("select p.reference from PaymentRequest p "
                        + "where p.merchantId = :merchantId and p.orderId = :orderId "
                        + "and p.status = com.payora.backend.paymentrequest.PaymentStatus.CREATED and p.expiresAt <= :now")
        List<String> findStaleReferencesForOrder(@Param("merchantId") Long merchantId,
                        @Param("orderId") String orderId, @Param("now") Instant now);
}