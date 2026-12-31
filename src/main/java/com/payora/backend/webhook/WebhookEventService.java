package com.payora.backend.webhook;

import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.PageResponse;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.transaction.HistoryProperties;
import com.payora.backend.webhook.dto.WebhookEventDto;

@Service
public class WebhookEventService {

    private static final Pattern EVENT_ID = Pattern.compile("^EVT-[A-Z2-9]{12}$");

    private final WebhookEventRepository events;
    private final WebhookEventPublisher publisher;
    private final MerchantService merchantService;
    private final HistoryProperties historyProps;

    public WebhookEventService(WebhookEventRepository events, WebhookEventPublisher publisher,
                               MerchantService merchantService, HistoryProperties historyProps) {
        this.events = events;
        this.publisher = publisher;
        this.merchantService = merchantService;
        this.historyProps = historyProps;
    }

    @Transactional(readOnly = true)
    public PageResponse<WebhookEventDto> list(Integer ownerId, WebhookEventStatus status, int page, int size) {
        if (page < 0 || size < 1) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "page must be 0 or more, and size at least 1");
        }
        Long merchantId = merchantService.getMerchantId(ownerId);
        Pageable pageable = PageRequest.of(page, Math.min(size, historyProps.maxPageSize()),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<WebhookEvent> result = (status == null)
                ? events.findByMerchantId(merchantId, pageable)
                : events.findByMerchantIdAndStatus(merchantId, status, pageable);
        return PageResponse.of(result, result.getContent().stream().map(e -> WebhookEventDto.of(e, false)).toList());
    }

    @Transactional(readOnly = true)
    public WebhookEventDto get(Integer ownerId, String rawEventId) {
        Long merchantId = merchantService.getMerchantId(ownerId);
        return events.findByEventIdAndMerchantId(normalize(rawEventId), merchantId)
                .map(e -> WebhookEventDto.of(e, true))
                .orElseThrow(() -> new AppException(ErrorCode.WEBHOOK_EVENT_NOT_FOUND));
    }

    @Transactional
    public WebhookEventDto resend(Integer ownerId, String rawEventId) {
        Long merchantId = merchantService.getMerchantId(ownerId);
        // Looked up by id AND merchant, under a lock: another merchant's event looks like it does not exist
        WebhookEvent event = events.findForUpdate(normalize(rawEventId), merchantId)
                .orElseThrow(() -> new AppException(ErrorCode.WEBHOOK_EVENT_NOT_FOUND));
        event.resend(Instant.now());
        return WebhookEventDto.of(event, false);
    }

    /** A test event, so a merchant can check the URL and the signature check before real money flows. */
    @Transactional
    public WebhookEventDto sendTest(Integer ownerId) {
        Long merchantId = merchantService.requireActiveMerchantId(ownerId);
        JsonObject data = new JsonObject().string("message", "This is a test event from Payora");
        WebhookEvent event = publisher.publish(merchantId, WebhookEventType.WEBHOOK_TEST, data)
                .orElseThrow(() -> new AppException(ErrorCode.WEBHOOK_NOT_CONFIGURED,
                        "Set up and enable your webhook first"));
        return WebhookEventDto.of(event, false);
    }

    private String normalize(String raw) {
        String eventId = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!EVENT_ID.matcher(eventId).matches()) {
            throw new AppException(ErrorCode.WEBHOOK_EVENT_NOT_FOUND);
        }
        return eventId;
    }
}