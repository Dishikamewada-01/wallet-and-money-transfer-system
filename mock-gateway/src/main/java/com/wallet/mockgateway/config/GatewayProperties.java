package com.wallet.mockgateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(int successPercent,
                                int failedPercent,
                                long pendingSeconds,
                                long timeoutDelayMs)
{}