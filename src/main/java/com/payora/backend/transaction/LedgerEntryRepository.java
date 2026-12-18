package com.payora.backend.transaction;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByTransactionIdInAndWalletId(Collection<Long> transactionIds, Long walletId);

}