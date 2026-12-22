package com.wallet.walletservice.common.util;

import org.springframework.http.HttpStatus;

import com.wallet.walletservice.common.exception.ApiException;

public final class IdempotencyKeys {

    private IdempotencyKeys() {}

    public static String validate(String key) {
        if (key == null || key.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "MISSING_IDEMPOTENCY_KEY", "Idempotency-Key header is required");
        }
        String trimmed = key.trim();
        if (trimmed.length() > 80) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must be at most 80 characters");
        }
        return trimmed;
    }
}