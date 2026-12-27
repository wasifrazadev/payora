package com.payora.backend.paymentrequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.payment.expiry-job-enabled", havingValue = "true", matchIfMissing = true)
public class PaymentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentExpiryJob.class);

    private final PaymentRequestService payments;

    public PaymentExpiryJob(PaymentRequestService payments) {
        this.payments = payments;
    }

    @Scheduled(fixedDelayString = "${app.payment.expiry-job-interval-ms:60000}")
    public void run() {
        int expired = payments.expireStale();
        if (expired > 0) {
            log.info("Marked {} unpaid payments as expired", expired);
        }
    }
}