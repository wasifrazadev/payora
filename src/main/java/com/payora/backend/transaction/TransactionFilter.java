package com.payora.backend.transaction;

import java.time.LocalDate;

public record TransactionFilter(
        TransactionType type,
        TransactionStatus status,
        FlowDirection direction,
        LocalDate from,
        LocalDate to
) {}