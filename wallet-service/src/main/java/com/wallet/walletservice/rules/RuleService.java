package com.wallet.walletservice.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.transaction.TransactionStatus;
import com.wallet.walletservice.transaction.TransactionType;
import com.wallet.walletservice.transaction.WalletTransactionRepository;

@Service
public class RuleService {

    private final TransferRuleRepository ruleRepository;
    private final WalletTransactionRepository transactionRepository;
    private final ZoneId zone;

    public RuleService(TransferRuleRepository ruleRepository,
                       WalletTransactionRepository transactionRepository,
                       @Value("${app.rules.zone:Asia/Kolkata}") String zone) {
        this.ruleRepository = ruleRepository;
        this.transactionRepository = transactionRepository;
        this.zone = ZoneId.of(zone);
    }

    // one add money, transfer or withdraw cannot be above the limit
    public void checkPerTransactionLimit(BigDecimal amount) {
        activeValue(RuleType.PER_TXN_LIMIT).ifPresent(limit -> {
            if (amount.compareTo(limit) > 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "LIMIT_EXCEEDED",
                        "Amount is above the per-transaction limit of " + limit.toPlainString());
            }
        });
    }

    // money going out of this wallet today (transfers and withdraws) plus this amount
    public void checkDailyLimit(Long walletId, BigDecimal amount) {
        Optional<BigDecimal> rule = activeValue(RuleType.DAILY_LIMIT);
        if (rule.isEmpty()) {
            return;
        }
        BigDecimal limit = rule.get();

        BigDecimal used = transactionRepository.sumAmountSince(
                walletId,
                List.of(TransactionType.TRANSFER, TransactionType.WITHDRAW),
                List.of(TransactionStatus.SUCCESS, TransactionStatus.PENDING),
                startOfToday());
        if (used == null) {
            used = BigDecimal.ZERO;
        }

        if (used.add(amount).compareTo(limit) > 0) {
            // always show 2 decimal places, even when the answer is zero
            BigDecimal remaining = limit.subtract(used)
                    .max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            throw new ApiException(HttpStatus.BAD_REQUEST, "DAILY_LIMIT_EXCEEDED",
                    "Daily limit of " + limit.toPlainString()
                            + " exceeded. You can still send " + remaining.toPlainString() + " today");
        }
    }

    // the balance after the debit must stay at or above the minimum
    public void checkMinBalance(BigDecimal balanceAfter) {
        activeValue(RuleType.MIN_BALANCE).ifPresent(min -> {
            if (balanceAfter.compareTo(min) < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "MIN_BALANCE_VIOLATION",
                        "Balance after this transaction must stay at least " + min.toPlainString());
            }
        });
    }

    private Optional<BigDecimal> activeValue(RuleType type) {
        return ruleRepository.findByRuleTypeAndActiveTrue(type).map(TransferRule::getValue);
    }

    private Instant startOfToday() {
        return LocalDate.now(zone).atStartOfDay(zone).toInstant();
    }
}