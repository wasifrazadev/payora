package com.payora.backend.webhook;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, Long> {

    /**
     * The due events, locked for this worker. SKIP LOCKED: events another worker is claiming right now are
     * simply left out, so two workers never take the same event.
     */
    @Query(value = """
            SELECT * FROM webhook_events
            WHERE status = 'PENDING' AND next_attempt_at <= :now
            ORDER BY next_attempt_at, id
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<WebhookEvent> lockDue(@Param("now") Instant now, @Param("limit") int limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from WebhookEvent e where e.id = :id")
    Optional<WebhookEvent> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from WebhookEvent e where e.eventId = :eventId and e.merchantId = :merchantId")
    Optional<WebhookEvent> findForUpdate(@Param("eventId") String eventId, @Param("merchantId") Long merchantId);

    Optional<WebhookEvent> findByEventIdAndMerchantId(String eventId, Long merchantId);

    Page<WebhookEvent> findByMerchantId(Long merchantId, Pageable pageable);

    Page<WebhookEvent> findByMerchantIdAndStatus(Long merchantId, WebhookEventStatus status, Pageable pageable);
}