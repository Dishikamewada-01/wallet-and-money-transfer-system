package com.wallet.walletservice.ledger;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import io.lettuce.core.dynamic.annotation.Param;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByTransactionId(Long transactionId);

    // reconciliation: credits minus debits for one wallet
    @Query("""
        select coalesce(sum(case when e.entryType =
                 com.wallet.walletservice.ledger.EntryType.CREDIT
               then e.amount else -e.amount end), 0)
        from LedgerEntry e where e.wallet.id = :walletId
        """)
    BigDecimal netAmountForWallet(@Param("walletId") Long walletId);
}
