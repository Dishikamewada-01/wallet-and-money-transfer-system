package com.wallet.walletservice.wallet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.common.util.IdempotencyKeys;
import com.wallet.walletservice.gateway.GatewayResult;
import com.wallet.walletservice.gateway.PaymentGateway;
import com.wallet.walletservice.rules.RuleService;
import com.wallet.walletservice.transaction.TransactionRecorder;
import com.wallet.walletservice.transaction.TransactionResponse;

@Service
public class AddMoneyService {

    private final TransactionRecorder recorder;
    private final PaymentGateway paymentGateway;
    private final RuleService ruleService;

    public AddMoneyService(TransactionRecorder recorder,
                           PaymentGateway paymentGateway,
                           RuleService ruleService) {
        this.recorder = recorder;
        this.paymentGateway = paymentGateway;
        this.ruleService = ruleService;
    }

    // NO @Transactional here: we must not hold a DB transaction during the HTTP call
    public TransactionResponse addMoney(Long userId, String idempotencyKey,
                                        BigDecimal rawAmount) {
        String key = IdempotencyKeys.validate(idempotencyKey);
        BigDecimal amount = rawAmount.setScale(2, RoundingMode.UNNECESSARY);

        // 1. same key again? return the old result, no new charge
        Optional<TransactionResponse> existing = recorder.findExisting(userId, key, amount);
        if (existing.isPresent()) {
            return existing.get();
        }

        // 2. rules (after the key lookup, so a repeated request keeps its old result)
        ruleService.checkPerTransactionLimit(amount);

        // 3. save a PENDING transaction (committed before we call the gateway)
        TransactionResponse created;
        try {
            created = recorder.createPendingAddMoney(userId, amount, key);
        } catch (DataIntegrityViolationException e) {
            return recorder.findExisting(userId, key, amount)
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                            "DUPLICATE_REQUEST", "The same request is already being processed"));
        }

        // 4. call the gateway (slow, outside any DB transaction)
        GatewayResult result = paymentGateway.charge(created.referenceId(), amount);

        // 5. act on the result
        return switch (result.status()) {
            case SUCCESS -> recorder.completeAddMoney(created.referenceId(), result.gatewayRef());
            case FAILED -> recorder.markFailed(created.referenceId(),
                    result.gatewayRef(), result.message());
            case PENDING, UNKNOWN, NOT_FOUND ->
                    recorder.keepPending(created.referenceId(), result.gatewayRef());
        };
    }
}