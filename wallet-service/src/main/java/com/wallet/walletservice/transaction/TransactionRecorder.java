package com.wallet.walletservice.transaction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.ledger.EntryType;
import com.wallet.walletservice.ledger.LedgerEntry;
import com.wallet.walletservice.ledger.LedgerEntryRepository;
import com.wallet.walletservice.user.User;
import com.wallet.walletservice.user.UserRepository;
import com.wallet.walletservice.wallet.Wallet;
import com.wallet.walletservice.wallet.WalletRepository;

@Service
public class TransactionRecorder {

    private final WalletTransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final UserRepository userRepository;

    public TransactionRecorder(WalletTransactionRepository transactionRepository,
                               WalletRepository walletRepository,
                               LedgerEntryRepository ledgerEntryRepository,
                               UserRepository userRepository) {
        this.transactionRepository = transactionRepository;
        this.walletRepository = walletRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.userRepository = userRepository;
    }

    // ---------- idempotency check ----------
    @Transactional(readOnly = true)
    public Optional<TransactionResponse> findExisting(Long userId, String key,
                                                      BigDecimal amount) {
        return transactionRepository
                .findByInitiatedByIdAndIdempotencyKey(userId, key)
                .map(tx -> {
                    if (tx.getType() != TransactionType.ADD_MONEY
                            || tx.getAmount().compareTo(amount) != 0) {
                        throw new ApiException(HttpStatus.CONFLICT,
                                "IDEMPOTENCY_KEY_REUSED",
                                "This Idempotency-Key was already used for a different request");
                    }
                    return TransactionResponse.from(tx, tx.getToWallet().getBalance());
                });
    }

    // ---------- step 1: save the PENDING transaction (no money moves) ----------
    @Transactional
    public TransactionResponse createPendingAddMoney(Long userId, BigDecimal amount,
                                                     String key) {
        Wallet userWallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "WALLET_NOT_FOUND", "Wallet not found for this user"));

        if (!userWallet.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "WALLET_FROZEN", "Your wallet is frozen");
        }

        Wallet systemWallet = walletRepository.findBySystemTrue()
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "SYSTEM_WALLET_MISSING", "System wallet is not set up"));

        User user = userRepository.getReferenceById(userId);

        WalletTransaction tx = new WalletTransaction(
                newReferenceId(), TransactionType.ADD_MONEY, amount,
                systemWallet, userWallet, user, key, null);
        tx.markPending();
        transactionRepository.save(tx);

        return TransactionResponse.from(tx, userWallet.getBalance());
    }

    // ---------- step 2a: gateway said SUCCESS -> move the money ----------
    @Transactional
    public TransactionResponse completeAddMoney(String referenceId, String gatewayRef) {
        // lock order: transaction row first, then wallets by id
        WalletTransaction tx = lockTransaction(referenceId);

        if (tx.getStatus() != TransactionStatus.PENDING) {
            // someone else already finished it, do nothing
            return TransactionResponse.from(tx, tx.getToWallet().getBalance());
        }

        Long systemId = tx.getFromWallet().getId();
        Long userWalletId = tx.getToWallet().getId();

        List<Wallet> wallets =
                walletRepository.findAllByIdForUpdate(List.of(systemId, userWalletId));
        Wallet system = pick(wallets, systemId);
        Wallet userWallet = pick(wallets, userWalletId);

        BigDecimal amount = tx.getAmount();
        system.debit(amount);
        userWallet.credit(amount);

        ledgerEntryRepository.save(new LedgerEntry(
                tx, system, EntryType.DEBIT, amount, system.getBalance()));
        ledgerEntryRepository.save(new LedgerEntry(
                tx, userWallet, EntryType.CREDIT, amount, userWallet.getBalance()));

        tx.setGatewayRef(gatewayRef);
        tx.markSuccess();

        return TransactionResponse.from(tx, userWallet.getBalance());
    }

    // ---------- step 2b: gateway said FAILED ----------
    @Transactional
    public TransactionResponse markFailed(String referenceId, String gatewayRef,
                                          String reason) {
        WalletTransaction tx = lockTransaction(referenceId);
        if (tx.getStatus() == TransactionStatus.PENDING) {
            if (gatewayRef != null) {
                tx.setGatewayRef(gatewayRef);
            }
            tx.markFailed(reason);
        }
        return TransactionResponse.from(tx, tx.getToWallet().getBalance());
    }

    // ---------- step 2c: PENDING or UNKNOWN -> keep PENDING, save the gateway ref ----------
    @Transactional
    public TransactionResponse keepPending(String referenceId, String gatewayRef) {
        WalletTransaction tx = lockTransaction(referenceId);
        if (tx.getStatus() == TransactionStatus.PENDING
                && gatewayRef != null && tx.getGatewayRef() == null) {
            tx.setGatewayRef(gatewayRef);
        }
        return TransactionResponse.from(tx, tx.getToWallet().getBalance());
    }

    // ---------- helpers ----------
    private WalletTransaction lockTransaction(String referenceId) {
        return transactionRepository.findByReferenceIdForUpdate(referenceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "TRANSACTION_NOT_FOUND", "Transaction not found"));
    }

    private Wallet pick(List<Wallet> wallets, Long id) {
        return wallets.stream()
                .filter(w -> w.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "WALLET_NOT_FOUND", "Wallet not found"));
    }

    // example: TXN20261220A1B2C3D4
    private String newReferenceId() {
        String date = LocalDate.now(ZoneOffset.UTC)
                .format(DateTimeFormatter.BASIC_ISO_DATE);
        String random = UUID.randomUUID().toString()
                .replace("-", "").substring(0, 8).toUpperCase();
        return "TXN" + date + random;
    }
}