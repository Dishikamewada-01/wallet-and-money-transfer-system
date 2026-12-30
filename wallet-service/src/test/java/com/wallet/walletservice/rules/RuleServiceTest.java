package com.wallet.walletservice.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.transaction.WalletTransactionRepository;

@ExtendWith(MockitoExtension.class)
class RuleServiceTest {

    @Mock
    private TransferRuleRepository ruleRepository;

    @Mock
    private WalletTransactionRepository transactionRepository;

    private RuleService ruleService;

    @BeforeEach
    void setUp() {
        ruleService = new RuleService(ruleRepository, transactionRepository, "Asia/Kolkata");
    }

    // ---------- per-transaction limit ----------

    @Test
    void perTransactionLimit_amountBelowLimitPasses() {
        givenRule(RuleType.PER_TXN_LIMIT, "100.00");

        assertThatCode(() -> ruleService.checkPerTransactionLimit(new BigDecimal("99.99")))
                .doesNotThrowAnyException();
    }

    @Test
    void perTransactionLimit_amountEqualToLimitPasses() {
        givenRule(RuleType.PER_TXN_LIMIT, "100.00");

        assertThatCode(() -> ruleService.checkPerTransactionLimit(new BigDecimal("100.00")))
                .doesNotThrowAnyException();
    }

    @Test
    void perTransactionLimit_amountAboveLimitIsRefused() {
        givenRule(RuleType.PER_TXN_LIMIT, "100.00");

        assertThatThrownBy(() -> ruleService.checkPerTransactionLimit(new BigDecimal("100.01")))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    ApiException ex = (ApiException) e;
                    assertThat(ex.getCode()).isEqualTo("LIMIT_EXCEEDED");
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).contains("100.00");
                });
    }

    @Test
    void perTransactionLimit_noActiveRuleMeansNoLimit() {
        when(ruleRepository.findByRuleTypeAndActiveTrue(RuleType.PER_TXN_LIMIT))
                .thenReturn(Optional.empty());

        assertThatCode(() -> ruleService.checkPerTransactionLimit(new BigDecimal("9999999.00")))
                .doesNotThrowAnyException();
    }

    // ---------- minimum balance ----------

    @Test
    void minBalance_balanceAfterAboveMinimumPasses() {
        givenRule(RuleType.MIN_BALANCE, "100.00");

        assertThatCode(() -> ruleService.checkMinBalance(new BigDecimal("100.01")))
                .doesNotThrowAnyException();
    }

    @Test
    void minBalance_balanceAfterEqualToMinimumPasses() {
        givenRule(RuleType.MIN_BALANCE, "100.00");

        assertThatCode(() -> ruleService.checkMinBalance(new BigDecimal("100.00")))
                .doesNotThrowAnyException();
    }

    @Test
    void minBalance_balanceAfterBelowMinimumIsRefused() {
        givenRule(RuleType.MIN_BALANCE, "100.00");

        assertThatThrownBy(() -> ruleService.checkMinBalance(new BigDecimal("99.99")))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getCode())
                        .isEqualTo("MIN_BALANCE_VIOLATION"));
    }

    // ---------- daily limit ----------

    @Test
    void dailyLimit_totalExactlyAtLimitPasses() {
        givenRule(RuleType.DAILY_LIMIT, "500.00");
        givenUsedToday(1L, "400.00");

        assertThatCode(() -> ruleService.checkDailyLimit(1L, new BigDecimal("100.00")))
                .doesNotThrowAnyException();
    }

    @Test
    void dailyLimit_totalAboveLimitIsRefusedAndShowsRemainingAmount() {
        givenRule(RuleType.DAILY_LIMIT, "500.00");
        givenUsedToday(1L, "400.00");

        assertThatThrownBy(() -> ruleService.checkDailyLimit(1L, new BigDecimal("100.01")))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    ApiException ex = (ApiException) e;
                    assertThat(ex.getCode()).isEqualTo("DAILY_LIMIT_EXCEEDED");
                    assertThat(ex.getMessage()).contains("You can still send 100.00 today");
                });
    }

    @Test
    void dailyLimit_nothingSentYetTodayIsTreatedAsZero() {
        givenRule(RuleType.DAILY_LIMIT, "500.00");
        givenUsedToday(1L, null);

        assertThatCode(() -> ruleService.checkDailyLimit(1L, new BigDecimal("500.00")))
                .doesNotThrowAnyException();
    }

    @Test
    void dailyLimit_whenAlreadyOverLimitRemainingIsZero() {
        givenRule(RuleType.DAILY_LIMIT, "500.00");
        givenUsedToday(1L, "600.00");

        assertThatThrownBy(() -> ruleService.checkDailyLimit(1L, new BigDecimal("0.01")))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(e.getMessage())
                        .contains("You can still send 0.00 today"));
    }

    @Test
    void dailyLimit_noActiveRuleSkipsTheDatabaseSum() {
        when(ruleRepository.findByRuleTypeAndActiveTrue(RuleType.DAILY_LIMIT))
                .thenReturn(Optional.empty());

        assertThatCode(() -> ruleService.checkDailyLimit(1L, new BigDecimal("999999.00")))
                .doesNotThrowAnyException();
        verifyNoInteractions(transactionRepository);
    }

    // ---------- helpers ----------

    private void givenRule(RuleType type, String value) {
        when(ruleRepository.findByRuleTypeAndActiveTrue(type))
                .thenReturn(Optional.of(new TransferRule(type, new BigDecimal(value), true)));
    }

    private void givenUsedToday(Long walletId, String used) {
        when(transactionRepository.sumAmountSince(
                eq(walletId), anyCollection(), anyCollection(), any(Instant.class)))
                .thenReturn(used == null ? null : new BigDecimal(used));
    }
}