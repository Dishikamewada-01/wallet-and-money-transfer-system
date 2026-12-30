package com.wallet.walletservice.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.transaction.TransactionResponse;
import com.wallet.walletservice.transaction.TransactionStatus;
import com.wallet.walletservice.transaction.TransactionType;
import com.wallet.walletservice.user.Role;
import com.wallet.walletservice.user.User;
import com.wallet.walletservice.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final String KEY = "tr-001";
    private static final BigDecimal AMOUNT = new BigDecimal("100.00");

    @Mock
    private UserRepository userRepository;

    @Mock
    private TransferExecutor executor;

    private TransferService service;
    private User sender;
    private User receiver;

    @BeforeEach
    void setUp() {
        service = new TransferService(userRepository, executor);
        sender = user(1L, "dishika@example.com", "7999000000");
        receiver = user(2L, "friend@example.com", "9876543210");
    }

    // ---------- happy paths ----------

    @Test
    void transferByEmail_callsTheExecutorAndReturnsItsResult() {
        givenSender();
        givenReceiverByEmail();
        givenNothingExistsYet();
        TransactionResponse done = response();
        when(executor.execute(1L, 2L, KEY, AMOUNT, "Dinner split")).thenReturn(done);

        TransactionResponse result = service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, "Dinner split"));

        assertThat(result).isSameAs(done);
    }

    @Test
    void emailIsTrimmedAndLowercasedBeforeTheSearch() {
        givenSender();
        givenReceiverByEmail();
        givenNothingExistsYet();
        when(executor.execute(1L, 2L, KEY, AMOUNT, null)).thenReturn(response());

        service.transfer(1L, KEY, new TransferRequest("  FRIEND@Example.COM ", null, AMOUNT, null));

        verify(userRepository).findByEmail("friend@example.com");
    }

    @Test
    void transferByPhone_trimsThePhone() {
        givenSender();
        when(userRepository.findByPhone("9876543210")).thenReturn(Optional.of(receiver));
        givenNothingExistsYet();
        when(executor.execute(1L, 2L, KEY, AMOUNT, null)).thenReturn(response());

        service.transfer(1L, KEY, new TransferRequest(null, " 9876543210 ", AMOUNT, null));

        verify(userRepository).findByPhone("9876543210");
        verify(userRepository, never()).findByEmail(any());
    }

    @Test
    void blankRemarkBecomesNull() {
        givenSender();
        givenReceiverByEmail();
        givenNothingExistsYet();
        when(executor.execute(1L, 2L, KEY, AMOUNT, null)).thenReturn(response());

        service.transfer(1L, KEY, new TransferRequest("friend@example.com", null, AMOUNT, "   "));

        verify(executor).execute(1L, 2L, KEY, AMOUNT, null);
    }

    @Test
    void remarkIsTrimmed() {
        givenSender();
        givenReceiverByEmail();
        givenNothingExistsYet();
        when(executor.execute(1L, 2L, KEY, AMOUNT, "Dinner")).thenReturn(response());

        service.transfer(1L, KEY, new TransferRequest("friend@example.com", null, AMOUNT, "  Dinner  "));

        verify(executor).execute(1L, 2L, KEY, AMOUNT, "Dinner");
    }

    @Test
    void amountIsScaledToTwoDecimals() {
        givenSender();
        givenReceiverByEmail();
        givenNothingExistsYet();
        when(executor.execute(1L, 2L, KEY, AMOUNT, null)).thenReturn(response());

        service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, new BigDecimal("100"), null));

        verify(executor).execute(1L, 2L, KEY, new BigDecimal("100.00"), null);
    }

    // ---------- idempotency ----------

    @Test
    void sameKeyAgain_returnsTheOldResultWithoutTransferringAgain() {
        givenSender();
        givenReceiverByEmail();
        TransactionResponse old = response();
        when(executor.findExisting(1L, 2L, KEY, AMOUNT)).thenReturn(Optional.of(old));

        TransactionResponse result = service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, null));

        assertThat(result).isSameAs(old);
        verify(executor, never()).execute(any(), any(), any(), any(), any());
    }

    @Test
    void missingKey_isRefusedBeforeAnythingElseHappens() {
        assertThatThrownBy(() -> service.transfer(1L, null,
                new TransferRequest("friend@example.com", null, AMOUNT, null)))
                .satisfies(e -> assertCode(e, "MISSING_IDEMPOTENCY_KEY"));
        verifyNoInteractions(userRepository, executor);
    }

    @Test
    void twoIdenticalRequestsAtTheSameTime_theLoserGetsTheWinnersResult() {
        givenSender();
        givenReceiverByEmail();
        TransactionResponse winner = response();
        when(executor.findExisting(1L, 2L, KEY, AMOUNT))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(executor.execute(1L, 2L, KEY, AMOUNT, null))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        TransactionResponse result = service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, null));

        assertThat(result).isSameAs(winner);
    }

    @Test
    void duplicateKeyErrorButNoWinnerFound_theOriginalErrorIsThrown() {
        givenSender();
        givenReceiverByEmail();
        when(executor.findExisting(1L, 2L, KEY, AMOUNT)).thenReturn(Optional.empty());
        when(executor.execute(1L, 2L, KEY, AMOUNT, null))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void businessErrorsFromTheExecutorAreNotHidden() {
        givenSender();
        givenReceiverByEmail();
        givenNothingExistsYet();
        when(executor.execute(1L, 2L, KEY, AMOUNT, null)).thenThrow(
                new ApiException(HttpStatus.BAD_REQUEST, "INSUFFICIENT_BALANCE", "not enough"));

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, null)))
                .satisfies(e -> assertCode(e, "INSUFFICIENT_BALANCE"));
    }

    // ---------- receiver and sender checks ----------

    @Test
    void bothEmailAndPhone_isRefused() {
        givenSender();

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", "9876543210", AMOUNT, null)))
                .satisfies(e -> assertCode(e, "INVALID_RECEIVER"));
        verifyNoInteractions(executor);
    }

    @Test
    void neitherEmailNorPhone_isRefused_andBlankCountsAsMissing() {
        givenSender();

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("  ", null, AMOUNT, null)))
                .satisfies(e -> assertCode(e, "INVALID_RECEIVER"));
        verifyNoInteractions(executor);
    }

    @Test
    void unknownReceiver_isRefused() {
        givenSender();
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("nobody@example.com", null, AMOUNT, null)))
                .satisfies(e -> {
                    assertCode(e, "RECEIVER_NOT_FOUND");
                    assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });
        verifyNoInteractions(executor);
    }

    @Test
    void transferToYourself_isRefused() {
        givenSender();
        when(userRepository.findByEmail("dishika@example.com")).thenReturn(Optional.of(sender));

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("dishika@example.com", null, AMOUNT, null)))
                .satisfies(e -> assertCode(e, "SELF_TRANSFER_NOT_ALLOWED"));
        verifyNoInteractions(executor);
    }

    @Test
    void unknownSender_isRefusedAsUnauthorized() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, null)))
                .satisfies(e -> assertCode(e, "UNAUTHORIZED"));
        verifyNoInteractions(executor);
    }

    @Test
    void blockedSender_isRefusedBeforeTheReceiverIsLookedUp() {
        sender.block();
        givenSender();

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, null)))
                .satisfies(e -> {
                    assertCode(e, "USER_BLOCKED");
                    assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                });
        verify(userRepository, never()).findByEmail(any());
        verifyNoInteractions(executor);
    }

    @Test
    void blockedReceiver_isRefused() {
        receiver.block();
        givenSender();
        givenReceiverByEmail();

        assertThatThrownBy(() -> service.transfer(1L, KEY,
                new TransferRequest("friend@example.com", null, AMOUNT, null)))
                .satisfies(e -> assertCode(e, "RECEIVER_UNAVAILABLE"));
        verifyNoInteractions(executor);
    }

    // ---------- helpers ----------

    private void givenSender() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(sender));
    }

    private void givenReceiverByEmail() {
        when(userRepository.findByEmail("friend@example.com")).thenReturn(Optional.of(receiver));
    }

    private void givenNothingExistsYet() {
        when(executor.findExisting(1L, 2L, KEY, AMOUNT)).thenReturn(Optional.empty());
    }

    private User user(long id, String email, String phone) {
        User user = new User("User " + id, email, phone, "hash", Role.USER);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private TransactionResponse response() {
        return new TransactionResponse("TXN1", TransactionType.TRANSFER, TransactionStatus.SUCCESS,
                AMOUNT, null, null, "message", new BigDecimal("900.00"), Instant.now());
    }

    private static void assertCode(Throwable e, String code) {
        assertThat(e).isInstanceOf(ApiException.class);
        assertThat(((ApiException) e).getCode()).isEqualTo(code);
    }
}