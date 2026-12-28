package com.payora.backend.refund;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    Optional<Refund> findByMerchantIdAndIdempotencyKey(Long merchantId, String idempotencyKey);

    Optional<Refund> findByReferenceAndMerchantId(String reference, Long merchantId);

    Page<Refund> findByMerchantId(Long merchantId, Pageable pageable);

    Page<Refund> findByMerchantIdAndPaymentReference(Long merchantId, String paymentReference, Pageable pageable);
}