package com.wallet.mockgateway.common;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(String gatewayRef) {
        super("No payment for reference " + gatewayRef);
    }
}