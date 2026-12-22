package com.wallet.walletservice.transfer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.common.util.IdempotencyKeys;
import com.wallet.walletservice.transaction.TransactionResponse;
import com.wallet.walletservice.user.User;
import com.wallet.walletservice.user.UserRepository;
import com.wallet.walletservice.user.UserStatus;

@Service
public class TransferService {

    private final UserRepository userRepository;
    private final TransferExecutor executor;

    public TransferService(UserRepository userRepository, TransferExecutor executor) {
        this.userRepository = userRepository;
        this.executor = executor;
    }

    // no @Transactional here: the executor opens the transaction,
    // so we can catch a duplicate-key error after it rolled back
    public TransactionResponse transfer(Long senderUserId, String idempotencyKey,
                                        TransferRequest req) {
        String key = IdempotencyKeys.validate(idempotencyKey);
        BigDecimal amount = req.amount().setScale(2, RoundingMode.UNNECESSARY);
        String remark = (req.remark() == null || req.remark().isBlank())
                ? null : req.remark().trim();

        User sender = userRepository.findById(senderUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED", "User not found"));
        if (sender.getStatus() == UserStatus.BLOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "USER_BLOCKED", "Your account is blocked");
        }

        User receiver = resolveReceiver(req);
        if (receiver.getId().equals(sender.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "SELF_TRANSFER_NOT_ALLOWED", "You cannot transfer money to yourself");
        }
        if (receiver.getStatus() == UserStatus.BLOCKED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "RECEIVER_UNAVAILABLE", "Receiver cannot receive money right now");
        }

        // 1. same key again? return the old result
        Optional<TransactionResponse> existing =
                executor.findExisting(sender.getId(), receiver.getId(), key, amount);
        if (existing.isPresent()) {
            return existing.get();
        }

        // 2. do the transfer in one DB transaction
        try {
            return executor.execute(sender.getId(), receiver.getId(), key, amount, remark);
        } catch (DataIntegrityViolationException e) {
            // two identical requests arrived together, the other one won
            return executor.findExisting(sender.getId(), receiver.getId(), key, amount)
                    .orElseThrow(() -> e);
        }
    }

    private User resolveReceiver(TransferRequest req) {
        boolean hasEmail = req.toEmail() != null && !req.toEmail().isBlank();
        boolean hasPhone = req.toPhone() != null && !req.toPhone().isBlank();

        if (hasEmail == hasPhone) {   // both given, or none given
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RECEIVER",
                    "Send either toEmail or toPhone (only one of them)");
        }

        Optional<User> receiver = hasEmail
                ? userRepository.findByEmail(req.toEmail().trim().toLowerCase())
                : userRepository.findByPhone(req.toPhone().trim());

        return receiver.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                "RECEIVER_NOT_FOUND", "No user found for this email or phone"));
    }
}