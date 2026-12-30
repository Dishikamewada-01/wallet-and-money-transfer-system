package com.wallet.walletservice.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.gateway.GatewayResult;
import com.wallet.walletservice.gateway.GatewayStatus;
import com.wallet.walletservice.gateway.PaymentGateway;
import com.wallet.walletservice.rules.RuleService;
import com.wallet.walletservice.transaction.TransactionRecorder;
import com.wallet.walletservice.transaction.TransactionResponse;
import com.wallet.walletservice.transaction.TransactionStatus;
import com.wallet.walletservice.transaction.TransactionType;

@ExtendWith(MockitoExtension.class)
class AddMoneyServiceTest {

    private static final Long USER_ID = 1L;
    private static final String KEY = "add-001";
    private static final BigDecimal AMOUNT = new BigDecimal("100.11");

    @Mock
    private TransactionRecorder recorder;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private RuleService ruleService;

    private AddMoneyService service;

    @BeforeEach
    void setUp() {
        service = new AddMoneyService(recorder, paymentGateway, ruleService);
    }

    // ---------- gateway results ----------

    @Test
    void gatewaySuccess_completesTheTransaction() {
        givenNothingExistsAndPendingRowIsSaved();
        when(paymentGateway.charge("TXN1", AMOUNT))
                .thenReturn(new GatewayResult("GW_1", GatewayStatus.SUCCESS, "Payment completed"));
        TransactionResponse done = response(TransactionStatus.SUCCESS, "GW_1");
        when(recorder.completeAddMoney("TXN1", "GW_1")).thenReturn(done);

        TransactionResponse result = service.addMoney(USER_ID, KEY, AMOUNT);

        assertThat(result).isSameAs(done);
        verify(recorder, never()).markFailed(any(), any(), any());
        verify(recorder, never()).keepPending(any(), any());
    }

    @Test
    void gatewayFailed_marksTheTransactionFailedAndMovesNoMoney() {
        givenNothingExistsAndPendingRowIsSaved();
        when(paymentGateway.charge("TXN1", AMOUNT))
                .thenReturn(new GatewayResult("GW_2", GatewayStatus.FAILED, "Payment declined by bank"));
        TransactionResponse failed = response(TransactionStatus.FAILED, "GW_2");
        when(recorder.markFailed("TXN1", "GW_2", "Payment declined by bank")).thenReturn(failed);

        TransactionResponse result = service.addMoney(USER_ID, KEY, AMOUNT);

        assertThat(result).isSameAs(failed);
        verify(recorder, never()).completeAddMoney(any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = GatewayStatus.class, names = {"PENDING", "UNKNOWN", "NOT_FOUND"})
    void gatewayPendingOrUnknown_keepsTheTransactionPending(GatewayStatus status) {
        givenNothingExistsAndPendingRowIsSaved();
        when(paymentGateway.charge("TXN1", AMOUNT))
                .thenReturn(new GatewayResult(null, status, null));
        TransactionResponse pending = response(TransactionStatus.PENDING, null);
        when(recorder.keepPending("TXN1", null)).thenReturn(pending);

        TransactionResponse result = service.addMoney(USER_ID, KEY, AMOUNT);

        assertThat(result).isSameAs(pending);
        verify(recorder, never()).completeAddMoney(any(), any());
        verify(recorder, never()).markFailed(any(), any(), any());
    }

    // ---------- idempotency ----------

    @Test
    void sameKeyAgain_returnsTheOldResultAndNeverCallsTheGateway() {
        TransactionResponse old = response(TransactionStatus.SUCCESS, "GW_1");
        when(recorder.findExisting(USER_ID, KEY, AMOUNT)).thenReturn(Optional.of(old));

        TransactionResponse result = service.addMoney(USER_ID, KEY, AMOUNT);

        assertThat(result).isSameAs(old);
        verifyNoInteractions(paymentGateway, ruleService);
        verify(recorder, never()).createPendingAddMoney(any(), any(), any());
    }

    @Test
    void keyReusedForADifferentRequest_isRefused() {
        when(recorder.findExisting(USER_ID, KEY, AMOUNT)).thenThrow(
                new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED", "key reused"));

        assertThatThrownBy(() -> service.addMoney(USER_ID, KEY, AMOUNT))
                .satisfies(e -> assertCode(e, "IDEMPOTENCY_KEY_REUSED"));
        verifyNoInteractions(paymentGateway);
    }

    @Test
    void missingKey_isRefusedBeforeAnythingElseHappens() {
        assertThatThrownBy(() -> service.addMoney(USER_ID, null, AMOUNT))
                .satisfies(e -> assertCode(e, "MISSING_IDEMPOTENCY_KEY"));
        verifyNoInteractions(recorder, paymentGateway, ruleService);
    }

    @Test
    void twoIdenticalRequestsAtTheSameTime_theLoserGetsTheWinnersResult() {
        TransactionResponse winner = response(TransactionStatus.SUCCESS, "GW_1");
        when(recorder.findExisting(USER_ID, KEY, AMOUNT))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(recorder.createPendingAddMoney(USER_ID, AMOUNT, KEY))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        TransactionResponse result = service.addMoney(USER_ID, KEY, AMOUNT);

        assertThat(result).isSameAs(winner);
        verifyNoInteractions(paymentGateway);
    }

    @Test
    void duplicateKeyErrorButNoWinnerFound_returnsDuplicateRequest() {
        when(recorder.findExisting(USER_ID, KEY, AMOUNT)).thenReturn(Optional.empty());
        when(recorder.createPendingAddMoney(USER_ID, AMOUNT, KEY))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> service.addMoney(USER_ID, KEY, AMOUNT))
                .satisfies(e -> {
                    assertCode(e, "DUPLICATE_REQUEST");
                    assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                });
        verifyNoInteractions(paymentGateway);
    }

    // ---------- rules and amount ----------

    @Test
    void amountAboveTheLimit_isRefusedBeforeAnythingIsSaved() {
        when(recorder.findExisting(USER_ID, KEY, AMOUNT)).thenReturn(Optional.empty());
        doThrow(new ApiException(HttpStatus.BAD_REQUEST, "LIMIT_EXCEEDED", "too high"))
                .when(ruleService).checkPerTransactionLimit(AMOUNT);

        assertThatThrownBy(() -> service.addMoney(USER_ID, KEY, AMOUNT))
                .satisfies(e -> assertCode(e, "LIMIT_EXCEEDED"));
        verify(recorder, never()).createPendingAddMoney(any(), any(), any());
        verifyNoInteractions(paymentGateway);
    }

    @Test
    void amountIsScaledToTwoDecimalsBeforeUse() {
        BigDecimal scaled = new BigDecimal("100.00");
        when(recorder.findExisting(USER_ID, KEY, scaled)).thenReturn(Optional.empty());
        when(recorder.createPendingAddMoney(USER_ID, scaled, KEY))
                .thenReturn(response(TransactionStatus.PENDING, null));
        when(paymentGateway.charge("TXN1", scaled))
                .thenReturn(new GatewayResult("GW_1", GatewayStatus.SUCCESS, "ok"));
        when(recorder.completeAddMoney("TXN1", "GW_1"))
                .thenReturn(response(TransactionStatus.SUCCESS, "GW_1"));

        service.addMoney(USER_ID, KEY, new BigDecimal("100"));

        verify(paymentGateway).charge("TXN1", scaled);
        verify(ruleService).checkPerTransactionLimit(scaled);
    }

    // ---------- helpers ----------

    private void givenNothingExistsAndPendingRowIsSaved() {
        when(recorder.findExisting(USER_ID, KEY, AMOUNT)).thenReturn(Optional.empty());
        when(recorder.createPendingAddMoney(USER_ID, AMOUNT, KEY))
                .thenReturn(response(TransactionStatus.PENDING, null));
    }

    private TransactionResponse response(TransactionStatus status, String gatewayRef) {
        return new TransactionResponse("TXN1", TransactionType.ADD_MONEY, status, AMOUNT,
                gatewayRef, null, "message", new BigDecimal("0.00"), Instant.now());
    }

    private static void assertCode(Throwable e, String code) {
        assertThat(e).isInstanceOf(ApiException.class);
        assertThat(((ApiException) e).getCode()).isEqualTo(code);
    }
}