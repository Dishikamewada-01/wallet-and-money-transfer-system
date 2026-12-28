package com.wallet.walletservice.transfer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.common.util.ReferenceIds;
import com.wallet.walletservice.ledger.EntryType;
import com.wallet.walletservice.ledger.LedgerEntry;
import com.wallet.walletservice.ledger.LedgerEntryRepository;
import com.wallet.walletservice.rules.RuleService;
import com.wallet.walletservice.transaction.TransactionResponse;
import com.wallet.walletservice.transaction.TransactionType;
import com.wallet.walletservice.transaction.WalletTransaction;
import com.wallet.walletservice.transaction.WalletTransactionRepository;
import com.wallet.walletservice.user.User;
import com.wallet.walletservice.user.UserRepository;
import com.wallet.walletservice.wallet.Wallet;
import com.wallet.walletservice.wallet.WalletRepository;

@Service
public class TransferExecutor {

    private final WalletTransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final UserRepository userRepository;
    private final RuleService ruleService;

    public TransferExecutor(WalletTransactionRepository transactionRepository,
                            WalletRepository walletRepository,
                            LedgerEntryRepository ledgerEntryRepository,
                            UserRepository userRepository,
                            RuleService ruleService) {
        this.transactionRepository = transactionRepository;
        this.walletRepository = walletRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.userRepository = userRepository;
        this.ruleService = ruleService;
    }

    // quick check before any lock
    @Transactional(readOnly = true)
    public Optional<TransactionResponse> findExisting(Long senderUserId, Long receiverUserId,
                                                      String key, BigDecimal amount) {
        Long receiverWalletId = walletRepository.findIdByUserId(receiverUserId).orElse(null);
        return lookup(senderUserId, receiverWalletId, key, amount);
    }

    @Transactional
    public TransactionResponse execute(Long senderUserId, Long receiverUserId,
                                       String key, BigDecimal amount, String remark) {

        // 1. only ids here, we must not load the wallets before the lock
        Long senderWalletId = walletRepository.findIdByUserId(senderUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "WALLET_NOT_FOUND", "Your wallet was not found"));
        Long receiverWalletId = walletRepository.findIdByUserId(receiverUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "RECEIVER_NOT_FOUND", "Receiver wallet was not found"));

        // 2. lock both wallets, the query sorts by id (no deadlock)
        List<Wallet> wallets =
                walletRepository.findAllByIdForUpdate(List.of(senderWalletId, receiverWalletId));
        Wallet sender = pick(wallets, senderWalletId);
        Wallet receiver = pick(wallets, receiverWalletId);

        // 3. same key again? an identical request may have finished while we waited
        Optional<TransactionResponse> existing =
                lookup(senderUserId, receiverWalletId, key, amount);
        if (existing.isPresent()) {
            return existing.get();
        }

        // 4. checks, on the locked and fresh balances
        if (!sender.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "WALLET_FROZEN", "Your wallet is frozen");
        }
        if (!receiver.isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "RECEIVER_UNAVAILABLE", "Receiver cannot receive money right now");
        }

        ruleService.checkPerTransactionLimit(amount);

        if (sender.getBalance().compareTo(amount) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "INSUFFICIENT_BALANCE", "Wallet balance is not enough for this transfer");
        }

        ruleService.checkMinBalance(sender.getBalance().subtract(amount));
        ruleService.checkDailyLimit(senderWalletId, amount);

        // 5. save the transaction and move the money
        User initiator = userRepository.getReferenceById(senderUserId);
        WalletTransaction tx = new WalletTransaction(
                ReferenceIds.newTransactionReference(), TransactionType.TRANSFER,
                amount, sender, receiver, initiator, key, remark);

        sender.debit(amount);
        receiver.credit(amount);
        tx.markSuccess();
        transactionRepository.save(tx);

        ledgerEntryRepository.save(new LedgerEntry(
                tx, sender, EntryType.DEBIT, amount, sender.getBalance()));
        ledgerEntryRepository.save(new LedgerEntry(
                tx, receiver, EntryType.CREDIT, amount, receiver.getBalance()));

        return TransactionResponse.from(tx, sender.getBalance());
    }

    // ---------- helpers ----------
    private Optional<TransactionResponse> lookup(Long senderUserId, Long receiverWalletId,
                                                 String key, BigDecimal amount) {
        return transactionRepository
                .findByInitiatedByIdAndIdempotencyKey(senderUserId, key)
                .map(tx -> {
                    boolean sameRequest = tx.getType() == TransactionType.TRANSFER
                            && tx.getAmount().compareTo(amount) == 0
                            && tx.getToWallet() != null
                            && tx.getToWallet().getId().equals(receiverWalletId);
                    if (!sameRequest) {
                        throw new ApiException(HttpStatus.CONFLICT,
                                "IDEMPOTENCY_KEY_REUSED",
                                "This Idempotency-Key was already used for a different request");
                    }
                    return TransactionResponse.from(tx, tx.getFromWallet().getBalance());
                });
    }

    private Wallet pick(List<Wallet> wallets, Long id) {
        return wallets.stream()
                .filter(w -> w.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "WALLET_NOT_FOUND", "Wallet not found"));
    }
}