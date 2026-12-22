package com.wallet.walletservice.wallet;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.wallet.walletservice.transaction.TransactionResponse;
import com.wallet.walletservice.transaction.TransactionStatus;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletService walletService;
    private final AddMoneyService addMoneyService;

    public WalletController(WalletService walletService,
                            AddMoneyService addMoneyService) {
        this.walletService = walletService;
        this.addMoneyService = addMoneyService;
    }

    @GetMapping
    public WalletResponse getWallet(Authentication authentication) {
        Long userId = Long.valueOf(authentication.getName());
        return walletService.getMyWallet(userId);
    }

    @PostMapping("/add-money")
    public ResponseEntity<TransactionResponse> addMoney(
            Authentication authentication,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody AddMoneyRequest request) {

        Long userId = Long.valueOf(authentication.getName());
        TransactionResponse response =
                addMoneyService.addMoney(userId, idempotencyKey, request.amount());

        // PENDING -> 202 Accepted, everything else -> 200
        HttpStatus status = response.status() == TransactionStatus.PENDING
                ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }
}