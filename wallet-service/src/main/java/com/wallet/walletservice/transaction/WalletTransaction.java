package com.wallet.walletservice.transaction;

import java.math.BigDecimal;
import java.time.Instant;

import com.wallet.walletservice.user.User;
import com.wallet.walletservice.wallet.Wallet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "transactions")
public class WalletTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference_id", nullable = false, unique = true, length = 40)
    private String referenceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_wallet_id")
    private Wallet fromWallet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_wallet_id")
    private Wallet toWallet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "initiated_by", nullable = false)
    private User initiatedBy;

    @Column(name = "idempotency_key", nullable = false, length = 80)
    private String idempotencyKey;

    @Column(name = "gateway_ref", length = 60)
    private String gatewayRef;

    @Column(name = "failure_reason")
    private String failureReason;

    private String remark;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WalletTransaction() {}

    public WalletTransaction(String referenceId, TransactionType type,
                             BigDecimal amount, Wallet fromWallet, Wallet toWallet,
                             User initiatedBy, String idempotencyKey, String remark) {
        this.referenceId = referenceId;
        this.type = type;
        this.status = TransactionStatus.INITIATED;
        this.amount = amount;
        this.fromWallet = fromWallet;
        this.toWallet = toWallet;
        this.initiatedBy = initiatedBy;
        this.idempotencyKey = idempotencyKey;
        this.remark = remark;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    // ---- status changes ----
    public void markPending() { this.status = TransactionStatus.PENDING; }
    public void markSuccess() { this.status = TransactionStatus.SUCCESS; }
    public void markFailed(String reason) {
        this.status = TransactionStatus.FAILED;
        this.failureReason = reason;
    }
    public void setGatewayRef(String gatewayRef) { this.gatewayRef = gatewayRef; }

    public Long getId() { return id; }
    public String getReferenceId() { return referenceId; }
    public TransactionType getType() { return type; }
    public TransactionStatus getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public Wallet getFromWallet() { return fromWallet; }
    public Wallet getToWallet() { return toWallet; }
    public User getInitiatedBy() { return initiatedBy; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getGatewayRef() { return gatewayRef; }
    public String getFailureReason() { return failureReason; }
    public String getRemark() { return remark; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}