package com.wallet.walletservice.gateway;

public record GatewayChargeResponse(String gatewayRef, String orderId,
                                    String status, String message) {}