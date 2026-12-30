package com.wallet.walletservice.rules;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "transfer_rules")
public class TransferRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_type", nullable = false, unique = true, length = 30)
    private RuleType ruleType;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal value;

    @Column(nullable = false)
    private boolean active = true;

    protected TransferRule() {}

    public void update(BigDecimal value, boolean active) {
        this.value = value;
        this.active = active;
    }

    public Long getId() { return id; }
    public RuleType getRuleType() { return ruleType; }
    public BigDecimal getValue() { return value; }
    public boolean isActive() { return active; }
    public TransferRule(RuleType ruleType, BigDecimal value, boolean active) {
        this.ruleType = ruleType;
        this.value = value;
        this.active = active;
    }
}