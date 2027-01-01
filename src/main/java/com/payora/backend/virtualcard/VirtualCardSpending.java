package com.payora.backend.virtualcard;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.springframework.stereotype.Component;

import com.payora.backend.payment.LimitProperties;
import com.payora.backend.transaction.TransactionRepository;
import com.payora.backend.transaction.TransactionStatus;

/** How much a card has spent today, in the same day boundaries as the other daily limits. */
@Component
public class VirtualCardSpending {

    private final TransactionRepository transactions;
    private final LimitProperties limits;

    public VirtualCardSpending(TransactionRepository transactions, LimitProperties limits) {
        this.transactions = transactions;
        this.limits = limits;
    }

    public BigDecimal spentToday(Long cardId, Instant now) {
        ZoneId zone = limits.zoneId();
        Instant since = now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant();
        BigDecimal sum = transactions.sumByVirtualCardSince(cardId,
                List.of(TransactionStatus.PENDING, TransactionStatus.COMPLETED), since);
        return sum == null ? BigDecimal.ZERO : sum;
    }
}