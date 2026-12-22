package com.wallet.walletservice.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(String baseUrl,
                                int connectTimeoutMs,
                                int readTimeoutMs) {}