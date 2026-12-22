package com.wallet.walletservice.wallet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.gateway.GatewayResult;
import com.wallet.walletservice.gateway.PaymentGateway;
import com.wallet.walletservice.transaction.TransactionRecorder;
import com.wallet.walletservice.transaction.TransactionResponse;

@Service
public class AddMoneyService {

    private final TransactionRecorder recorder;
    private final PaymentGateway paymentGateway;

    public AddMoneyService(TransactionRecorder recorder, PaymentGateway paymentGateway) {
        this.recorder = recorder;
        this.paymentGateway = paymentGateway;
    }

    // NO @Transactional here: we must not hold a DB transaction during the HTTP call
    public TransactionResponse addMoney(Long userId, String idempotencyKey,
                                        BigDecimal rawAmount) {
        String key = validateKey(idempotencyKey);
        BigDecimal amount = rawAmount.setScale(2, RoundingMode.UNNECESSARY);

        // 1. same key again? return the old result, no new charge
        Optional<TransactionResponse> existing = recorder.findExisting(userId, key, amount);
        if (existing.isPresent()) {
            return existing.get();
        }

        // 2. save a PENDING transaction (committed before we call the gateway)
        TransactionResponse created;
        try {
            created = recorder.createPendingAddMoney(userId, amount, key);
        } catch (DataIntegrityViolationException e) {
            // two requests with the same key arrived together, the other one won
            return recorder.findExisting(userId, key, amount)
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                            "DUPLICATE_REQUEST", "The same request is already being processed"));
        }

        // 3. call the gateway (slow, outside any DB transaction)
        GatewayResult result = paymentGateway.charge(created.referenceId(), amount);

        // 4. act on the result
        return switch (result.status()) {
            case SUCCESS -> recorder.completeAddMoney(created.referenceId(), result.gatewayRef());
            case FAILED -> recorder.markFailed(created.referenceId(),
                    result.gatewayRef(), result.message());
            case PENDING, UNKNOWN, NOT_FOUND ->
                    recorder.keepPending(created.referenceId(), result.gatewayRef());
        };
    }

    private String validateKey(String key) {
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