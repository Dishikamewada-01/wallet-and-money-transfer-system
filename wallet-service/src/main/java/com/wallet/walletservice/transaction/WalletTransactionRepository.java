package com.wallet.walletservice.transaction;

import java.math.BigDecimal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import io.lettuce.core.dynamic.annotation.Param;
import jakarta.persistence.LockModeType;

public interface WalletTransactionRepository
extends JpaRepository<WalletTransaction, Long> {

Optional<WalletTransaction> findByReferenceId(String referenceId);

// idempotency check
Optional<WalletTransaction> findByInitiatedByIdAndIdempotencyKey(
    Long userId, String idempotencyKey);


@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select t from WalletTransaction t where t.referenceId = :ref")
Optional<WalletTransaction> findByReferenceIdForUpdate(@Param("ref") String ref);

// reconciliation job: old PENDING transactions
List<WalletTransaction> findByStatusAndCreatedAtBefore(
    TransactionStatus status, Instant before);

// daily limit: how much this wallet already sent today
@Query("""
	    select sum(t.amount) from WalletTransaction t
	    where t.fromWallet.id = :walletId
	      and t.type in :types
	      and t.status in :statuses
	      and t.createdAt >= :since
	    """)
	BigDecimal sumAmountSince(@Param("walletId") Long walletId,
	                          @Param("types") Collection<TransactionType> types,
	                          @Param("statuses") Collection<TransactionStatus> statuses,
	                          @Param("since") Instant since);

List<WalletTransaction> findTop50ByStatusAndTypeAndCreatedAtBeforeOrderByCreatedAtAsc(
        TransactionStatus status, TransactionType type, Instant before);
}
