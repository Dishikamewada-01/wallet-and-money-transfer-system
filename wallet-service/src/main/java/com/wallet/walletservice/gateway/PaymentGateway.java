package com.wallet.walletservice.gateway;

import java.math.BigDecimal;

public interface PaymentGateway {

    GatewayResult charge(String orderId, BigDecimal amount);

    GatewayResult getChargeStatus(String gatewayRef);
    
 // ask by our own orderId (the transaction referenceId)
    GatewayResult getChargeStatusByOrder(String orderId);
}