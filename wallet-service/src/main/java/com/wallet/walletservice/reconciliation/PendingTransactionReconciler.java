package com.wallet.walletservice.reconciliation;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.wallet.walletservice.gateway.GatewayResult;
import com.wallet.walletservice.gateway.PaymentGateway;
import com.wallet.walletservice.transaction.TransactionRecorder;
import com.wallet.walletservice.transaction.TransactionStatus;
import com.wallet.walletservice.transaction.TransactionType;
import com.wallet.walletservice.transaction.WalletTransaction;
import com.wallet.walletservice.transaction.WalletTransactionRepository;

@Component
@ConditionalOnProperty(name = "app.reconciliation.enabled",
        havingValue = "true", matchIfMissing = true)
public class PendingTransactionReconciler {

    private static final Logger log =
            LoggerFactory.getLogger(PendingTransactionReconciler.class);

    private final WalletTransactionRepository transactionRepository;
    private final TransactionRecorder recorder;
    private final PaymentGateway paymentGateway;
    private final long minAgeSeconds;
    private final long notFoundAfterMinutes;

    public PendingTransactionReconciler(
            WalletTransactionRepository transactionRepository,
            TransactionRecorder recorder,
            PaymentGateway paymentGateway,
            @Value("${app.reconciliation.min-age-seconds:60}") long minAgeSeconds,
            @Value("${app.reconciliation.not-found-after-minutes:10}") long notFoundAfterMinutes) {
        this.transactionRepository = transactionRepository;
        this.recorder = recorder;
        this.paymentGateway = paymentGateway;
        this.minAgeSeconds = minAgeSeconds;
        this.notFoundAfterMinutes = notFoundAfterMinutes;
    }

    // no @Transactional here: we call the gateway, and the recorder opens short DB transactions
    @Scheduled(fixedDelayString = "${app.reconciliation.interval-ms:30000}")
    public void run() {
        try {
            reconcileOnce();
        } catch (Exception e) {
            log.error("Reconciliation run failed", e);
        }
    }

    public int reconcileOnce() {
        Instant cutoff = Instant.now().minusSeconds(minAgeSeconds);
        List<WalletTransaction> pending = transactionRepository
                .findTop50ByStatusAndTypeAndCreatedAtBeforeOrderByCreatedAtAsc(
                        TransactionStatus.PENDING, TransactionType.ADD_MONEY, cutoff);

        int resolved = 0;
        for (WalletTransaction tx : pending) {
            try {
                if (reconcile(tx)) {
                    resolved++;
                }
            } catch (Exception e) {
                // one bad row must not stop the others
                log.error("Reconciliation failed for {}", tx.getReferenceId(), e);
            }
        }
        if (!pending.isEmpty()) {
            log.info("Reconciliation: checked {} pending, resolved {}", pending.size(), resolved);
        }
        return resolved;
    }

    // returns true if the transaction was finished (SUCCESS or FAILED)
    private boolean reconcile(WalletTransaction tx) {
        String ref = tx.getReferenceId();
        GatewayResult result = paymentGateway.getChargeStatusByOrder(ref);

        switch (result.status()) {
            case SUCCESS -> {
                recorder.completeAddMoney(ref, result.gatewayRef());
                log.info("Reconciliation: {} completed as SUCCESS", ref);
                return true;
            }
            case FAILED -> {
                recorder.markFailed(ref, result.gatewayRef(),
                        "Payment failed at the gateway");
                log.info("Reconciliation: {} marked FAILED", ref);
                return true;
            }
            case NOT_FOUND -> {
                // the gateway never saw this order. Wait a grace time, then fail it.
                Instant limit = tx.getCreatedAt().plus(Duration.ofMinutes(notFoundAfterMinutes));
                if (Instant.now().isAfter(limit)) {
                    recorder.markFailed(ref, null, "Gateway has no record of this payment");
                    log.info("Reconciliation: {} marked FAILED (no record at gateway)", ref);
                    return true;
                }
                return false;
            }
            default -> {
                // PENDING or UNKNOWN: try again in the next run
                return false;
            }
        }
    }
}