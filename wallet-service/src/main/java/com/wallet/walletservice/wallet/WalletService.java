package com.wallet.walletservice.wallet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wallet.walletservice.common.exception.ApiException;

@Service
public class WalletService {

    private final WalletRepository walletRepository;

    public WalletService(WalletRepository walletRepository) {
        this.walletRepository = walletRepository;
    }

    @Transactional(readOnly = true)
    public WalletResponse getMyWallet(Long userId) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "WALLET_NOT_FOUND", "Wallet not found for this user"));

        return new WalletResponse(wallet.getId(), wallet.getBalance(),
                wallet.getCurrency(), wallet.getStatus());
    }
}