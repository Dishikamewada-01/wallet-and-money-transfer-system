package com.wallet.walletservice.gateway;

import java.math.BigDecimal;

public record GatewayChargeRequest(String orderId, BigDecimal amount, String currency) {}