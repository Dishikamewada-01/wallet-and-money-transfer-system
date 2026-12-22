package com.wallet.walletservice.transaction;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(String referenceId,
                                  TransactionType type,
                                  TransactionStatus status,
                                  BigDecimal amount,
                                  String gatewayRef,
                                  String failureReason,
                                  String message,
                                  BigDecimal balance,
                                  Instant createdAt) {

    public static TransactionResponse from(WalletTransaction tx, BigDecimal balance) {
        String message = switch (tx.getStatus()) {
            case SUCCESS -> "Transaction completed successfully";
            case PENDING -> "Transaction is being processed. Balance will update after confirmation.";
            case FAILED -> "Transaction failed";
            case INITIATED -> "Transaction started";
        };
        return new TransactionResponse(tx.getReferenceId(), tx.getType(),
                tx.getStatus(), tx.getAmount(), tx.getGatewayRef(),
                tx.getFailureReason(), message, balance, tx.getCreatedAt());
    }
}