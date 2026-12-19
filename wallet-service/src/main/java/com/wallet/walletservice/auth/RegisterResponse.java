package com.wallet.walletservice.auth;

import java.math.BigDecimal;

public record RegisterResponse(Long userId, String name, String email,
                               Long walletId, BigDecimal balance) {}