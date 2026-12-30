package com.wallet.walletservice.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReferenceIdsTest {

    @Test
    void referenceHasTxnPrefixDateAndEightHexCharacters() {
        String ref = ReferenceIds.newTransactionReference();

        assertThat(ref).matches("^TXN\\d{8}[0-9A-F]{8}$");
        assertThat(ref).hasSize(19);
    }

    @Test
    void tenThousandReferencesAreAllDifferent() {
        long distinct = java.util.stream.IntStream.range(0, 10_000)
                .mapToObj(i -> ReferenceIds.newTransactionReference())
                .distinct()
                .count();

        assertThat(distinct).isEqualTo(10_000);
    }
}