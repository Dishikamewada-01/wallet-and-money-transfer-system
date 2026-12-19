package com.wallet.walletservice.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import io.lettuce.core.dynamic.annotation.Param;

public interface WalletTransactionRepository
extends JpaRepository<WalletTransaction, Long> {

Optional<WalletTransaction> findByReferenceId(String referenceId);

// idempotency check
Optional<WalletTransaction> findByInitiatedByIdAndIdempotencyKey(
    Long userId, String idempotencyKey);

// reconciliation job: old PENDING transactions
List<WalletTransaction> findByStatusAndCreatedAtBefore(
    TransactionStatus status, Instant before);

// daily limit: how much this wallet already sent today
@Query("""
select coalesce(sum(t.amount), 0) from WalletTransaction t
where t.fromWallet.id = :walletId
  and t.type in :types
  and t.status in :statuses
  and t.createdAt >= :since
""")
BigDecimal sumAmountSince(@Param("walletId") Long walletId,
                      @Param("types") Collection<TransactionType> types,
                      @Param("statuses") Collection<TransactionStatus> statuses,
                      @Param("since") Instant since);
}
