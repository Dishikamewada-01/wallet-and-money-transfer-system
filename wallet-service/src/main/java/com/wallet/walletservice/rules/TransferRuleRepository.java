package com.wallet.walletservice.rules;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRuleRepository extends JpaRepository<TransferRule, Long> {
    Optional<TransferRule> findByRuleTypeAndActiveTrue(RuleType ruleType);
}
