package com.wallet.walletservice.gateway;

public enum GatewayStatus {
    SUCCESS,     // gateway confirmed the payment
    FAILED,      // gateway rejected it, no money was charged
    PENDING,     // gateway is still processing
    UNKNOWN,     // timeout or server error: we do NOT know what happened
    NOT_FOUND    // gateway has no record of this payment
}