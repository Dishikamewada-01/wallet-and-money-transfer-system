package com.wallet.mockgateway.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;

import com.wallet.mockgateway.common.PaymentNotFoundException;
import com.wallet.mockgateway.config.GatewayProperties;

@Service
public class PaymentService {

    private final Map<String, PaymentRecord> byOrderId = new ConcurrentHashMap<>();
    private final Map<String, PaymentRecord> byGatewayRef = new ConcurrentHashMap<>();
    private final GatewayProperties props;

    public PaymentService(GatewayProperties props) {
        this.props = props;
    }

    // what the gateway decided, and if it should be slow
    private record Outcome(PaymentStatus status, boolean timeout) {}

    public ChargeResponse charge(ChargeRequest req) {
        // idempotency: same orderId always gives the same payment
        PaymentRecord existing = byOrderId.get(req.orderId());
        if (existing != null) {
            return toChargeResponse(existing);
        }

        Outcome outcome = decide(req.amount());
        PaymentRecord created = new PaymentRecord(
                "GW_" + UUID.randomUUID().toString().substring(0, 6),
                req.orderId(), req.amount(), outcome.status(), Instant.now());

        // protects from two parallel requests with the same orderId
        PaymentRecord previous = byOrderId.putIfAbsent(req.orderId(), created);
        if (previous != null) {
            return toChargeResponse(previous);
        }
        byGatewayRef.put(created.gatewayRef(), created);

        if (outcome.timeout()) {
            sleep(props.timeoutDelayMs());   // caller will time out, money is still charged
        }
        return toChargeResponse(created);
    }

    public PaymentStatusResponse getStatus(String gatewayRef) {
        PaymentRecord record = byGatewayRef.get(gatewayRef);
        if (record == null) {
            throw new PaymentNotFoundException(gatewayRef);
        }
        return toStatusResponse(record);
    }

    public PaymentStatusResponse getStatusByOrderId(String orderId) {
        PaymentRecord record = byOrderId.get(orderId);
        if (record == null) {
            throw new PaymentNotFoundException(orderId);
        }
        return toStatusResponse(record);
    }

    private PaymentStatusResponse toStatusResponse(PaymentRecord record) {
        Instant now = Instant.now();
        return new PaymentStatusResponse(record.gatewayRef(), record.orderId(),
                record.currentStatus(now, props.pendingSeconds()),
                record.amount(),
                record.updatedAt(now, props.pendingSeconds()));
    }

    // ---- decide the result from the paise part of the amount ----
    private Outcome decide(BigDecimal amount) {
        int paise = amount.setScale(2, RoundingMode.HALF_UP)
                .remainder(BigDecimal.ONE)
                .movePointRight(2)
                .intValue();

        return switch (paise) {
            case 11 -> new Outcome(PaymentStatus.SUCCESS, false);   // always success
            case 13 -> new Outcome(PaymentStatus.FAILED, false);    // always failed
            case 77 -> new Outcome(PaymentStatus.PENDING, false);   // success after 30 s
            case 99 -> new Outcome(PaymentStatus.SUCCESS, true);    // success, but reply is slow
            default -> randomOutcome();
        };
    }

    private Outcome randomOutcome() {
        int r = ThreadLocalRandom.current().nextInt(100);
        if (r < props.successPercent()) {
            return new Outcome(PaymentStatus.SUCCESS, false);
        }
        if (r < props.successPercent() + props.failedPercent()) {
            return new Outcome(PaymentStatus.FAILED, false);
        }
        return new Outcome(PaymentStatus.PENDING, false);
    }

    private ChargeResponse toChargeResponse(PaymentRecord record) {
        PaymentStatus status = record.currentStatus(Instant.now(), props.pendingSeconds());
        String message = switch (status) {
            case SUCCESS -> "Payment completed";
            case FAILED -> "Payment declined by bank";
            case PENDING -> "Payment is being processed";
        };
        return new ChargeResponse(record.gatewayRef(), record.orderId(), status, message);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}