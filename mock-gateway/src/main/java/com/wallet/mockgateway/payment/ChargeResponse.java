package com.wallet.mockgateway.payment;

public record ChargeResponse(String gatewayRef, String orderId,
                             PaymentStatus status, String message) {}