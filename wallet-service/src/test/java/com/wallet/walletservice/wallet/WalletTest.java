package com.wallet.walletservice.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.wallet.walletservice.user.Role;
import com.wallet.walletservice.user.User;

class WalletTest {

    private Wallet wallet;

    @BeforeEach
    void setUp() {
        User user = new User("Test User", "test@example.com", "7999000000", "hash", Role.USER);
        wallet = new Wallet(user);
    }

    @Test
    void newWalletStartsWithZeroBalanceAndIsActive() {
        assertThat(wallet.getBalance()).isEqualByComparingTo("0");
        assertThat(wallet.isActive()).isTrue();
        assertThat(wallet.isSystem()).isFalse();
    }

    @Test
    void creditAddsToBalance() {
        wallet.credit(new BigDecimal("100.50"));

        assertThat(wallet.getBalance()).isEqualByComparingTo("100.50");
    }

    @Test
    void debitSubtractsFromBalance() {
        wallet.credit(new BigDecimal("100.00"));

        wallet.debit(new BigDecimal("40.25"));

        assertThat(wallet.getBalance()).isEqualByComparingTo("59.75");
    }

    @Test
    void debitOfTheWholeBalanceIsAllowed() {
        wallet.credit(new BigDecimal("100.00"));

        wallet.debit(new BigDecimal("100.00"));

        assertThat(wallet.getBalance()).isEqualByComparingTo("0");
    }

    @Test
    void debitAboveBalanceIsRefusedAndBalanceStaysSame() {
        wallet.credit(new BigDecimal("50.00"));

        assertThatThrownBy(() -> wallet.debit(new BigDecimal("50.01")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("INSUFFICIENT_BALANCE");
        assertThat(wallet.getBalance()).isEqualByComparingTo("50.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "-0.01"})
    void creditWithZeroOrNegativeAmountIsRefused(String amount) {
        assertThatThrownBy(() -> wallet.credit(new BigDecimal(amount)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "-0.01"})
    void debitWithZeroOrNegativeAmountIsRefused(String amount) {
        wallet.credit(new BigDecimal("100.00"));

        assertThatThrownBy(() -> wallet.debit(new BigDecimal(amount)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nullAmountIsRefused() {
        assertThatThrownBy(() -> wallet.credit(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> wallet.debit(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void systemWalletCanGoNegative() {
        ReflectionTestUtils.setField(wallet, "system", true);

        wallet.debit(new BigDecimal("100.00"));

        assertThat(wallet.getBalance()).isEqualByComparingTo("-100.00");
    }

    @Test
    void freezeAndUnfreezeChangeTheStatus() {
        wallet.freeze();
        assertThat(wallet.isActive()).isFalse();

        wallet.unfreeze();
        assertThat(wallet.isActive()).isTrue();
    }
}