package com.wallet.walletservice.bank;

import java.time.Instant;

import com.wallet.walletservice.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "bank_accounts")
public class BankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "holder_name", nullable = false, length = 100)
    private String holderName;

    @Column(name = "account_number_masked", nullable = false, length = 20)
    private String accountNumberMasked;

    @Column(nullable = false, length = 15)
    private String ifsc;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected BankAccount() {}

    public BankAccount(User user, String holderName,
                       String accountNumberMasked, String ifsc) {
        this.user = user;
        this.holderName = holderName;
        this.accountNumberMasked = accountNumberMasked;
        this.ifsc = ifsc;
    }

    @PrePersist
    void onCreate() { this.createdAt = Instant.now(); }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getHolderName() { return holderName; }
    public String getAccountNumberMasked() { return accountNumberMasked; }
    public String getIfsc() { return ifsc; }
    public Instant getCreatedAt() { return createdAt; }
}
