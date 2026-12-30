package com.wallet.walletservice.common.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.wallet.walletservice.common.exception.ApiException;

class IdempotencyKeysTest {

    @Test
    void validKeyIsTrimmed() {
        assertThat(IdempotencyKeys.validate("  add-001  ")).isEqualTo("add-001");
    }

    @Test
    void keyWith80CharactersIsAllowed() {
        String key = "a".repeat(80);

        assertThat(IdempotencyKeys.validate(key)).isEqualTo(key);
    }

    @Test
    void nullKeyIsRefused() {
        assertThatThrownBy(() -> IdempotencyKeys.validate(null))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    ApiException ex = (ApiException) e;
                    assertThat(ex.getCode()).isEqualTo("MISSING_IDEMPOTENCY_KEY");
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }

    @Test
    void blankKeyIsRefused() {
        assertThatThrownBy(() -> IdempotencyKeys.validate("   "))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode())
                        .isEqualTo("MISSING_IDEMPOTENCY_KEY"));
    }

    @Test
    void keyLongerThan80CharactersIsRefused() {
        assertThatThrownBy(() -> IdempotencyKeys.validate("a".repeat(81)))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode())
                        .isEqualTo("INVALID_IDEMPOTENCY_KEY"));
    }
}