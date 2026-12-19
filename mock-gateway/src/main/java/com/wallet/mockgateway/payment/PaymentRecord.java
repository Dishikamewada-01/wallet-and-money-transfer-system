package com.wallet.mockgateway.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentRecord(String gatewayRef,
                            String orderId,
                            BigDecimal amount,
                            PaymentStatus status,
                            Instant createdAt) {

    // a PENDING payment becomes SUCCESS after pendingSeconds
    public PaymentStatus currentStatus(Instant now, long pendingSeconds) {
        if (status == PaymentStatus.PENDING
                && !now.isBefore(createdAt.plusSeconds(pendingSeconds))) {
            return PaymentStatus.SUCCESS;
        }
        return status;
    }

    public Instant updatedAt(Instant now, long pendingSeconds) {
        if (status == PaymentStatus.PENDING
                && currentStatus(now, pendingSeconds) == PaymentStatus.SUCCESS) {
            return createdAt.plusSeconds(pendingSeconds);
        }
        return createdAt;
    }
}