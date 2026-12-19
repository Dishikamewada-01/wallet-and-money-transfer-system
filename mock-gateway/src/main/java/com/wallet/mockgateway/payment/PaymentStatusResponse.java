package com.wallet.mockgateway.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentStatusResponse(String gatewayRef, String orderId,
                                    PaymentStatus status, BigDecimal amount,
                                    Instant updatedAt) {}