package com.wallet.walletservice.gateway;

import java.math.BigDecimal;

public record GatewayStatusResponse(String gatewayRef, String orderId,
                                    String status, BigDecimal amount,
                                    String updatedAt) {}