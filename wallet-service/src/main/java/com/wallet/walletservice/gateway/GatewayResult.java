package com.wallet.walletservice.gateway;

public record GatewayResult(String gatewayRef, GatewayStatus status, String message) {

    public static GatewayResult of(GatewayStatus status, String message) {
        return new GatewayResult(null, status, message);
    }
}