package com.wallet.walletservice.wallet;

import java.math.BigDecimal;

public record WalletResponse(Long walletId, BigDecimal balance,
                             String currency, WalletStatus status) {}