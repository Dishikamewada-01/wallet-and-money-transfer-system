package com.wallet.walletservice.gateway;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class MockPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(MockPaymentGateway.class);

    private final RestClient client;

    public MockPaymentGateway(RestClient gatewayRestClient) {
        this.client = gatewayRestClient;
    }

    @Override
    public GatewayResult charge(String orderId, BigDecimal amount) {
        try {
            GatewayChargeResponse res = client.post()
                    .uri("/mock/payments/charge")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new GatewayChargeRequest(orderId, amount, "INR"))
                    .retrieve()
                    .body(GatewayChargeResponse.class);
            if (res == null) {
                return GatewayResult.of(GatewayStatus.UNKNOWN, "Empty response from gateway");
            }
            return new GatewayResult(res.gatewayRef(), toStatus(res.status()), res.message());

        } catch (ResourceAccessException e) {
            log.warn("Gateway charge did not respond for order {}: {}", orderId, e.getMessage());
            return GatewayResult.of(GatewayStatus.UNKNOWN, "Gateway did not respond in time");

        } catch (RestClientResponseException e) {
            log.warn("Gateway charge error for order {}: {}", orderId, e.getStatusCode());
            return fromHttpError(e.getStatusCode());
        }
    }

    @Override
    public GatewayResult getChargeStatus(String gatewayRef) {
        return fetchStatus("/mock/payments/{id}", gatewayRef);
    }

    @Override
    public GatewayResult getChargeStatusByOrder(String orderId) {
        return fetchStatus("/mock/payments/by-order/{id}", orderId);
    }

    private GatewayResult fetchStatus(String uriTemplate, String id) {
        try {
            GatewayStatusResponse res = client.get()
                    .uri(uriTemplate, id)
                    .retrieve()
                    .body(GatewayStatusResponse.class);
            if (res == null) {
                return GatewayResult.of(GatewayStatus.UNKNOWN, "Empty response from gateway");
            }
            return new GatewayResult(res.gatewayRef(), toStatus(res.status()), null);

        } catch (ResourceAccessException e) {
            log.warn("Gateway status check did not respond for {}: {}", id, e.getMessage());
            return GatewayResult.of(GatewayStatus.UNKNOWN, "Gateway did not respond in time");

        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return GatewayResult.of(GatewayStatus.NOT_FOUND, "Gateway has no record");
            }
            log.warn("Gateway status error for {}: {}", id, e.getStatusCode());
            return GatewayResult.of(GatewayStatus.UNKNOWN, "Gateway error");
        }
    }

    private GatewayStatus toStatus(String value) {
        if (value == null) {
            return GatewayStatus.UNKNOWN;
        }
        return switch (value.toUpperCase()) {
            case "SUCCESS" -> GatewayStatus.SUCCESS;
            case "FAILED" -> GatewayStatus.FAILED;
            case "PENDING" -> GatewayStatus.PENDING;
            default -> GatewayStatus.UNKNOWN;
        };
    }

    private GatewayResult fromHttpError(HttpStatusCode status) {
        if (status.is4xxClientError()) {
            return GatewayResult.of(GatewayStatus.FAILED, "Gateway rejected the request");
        }
        return GatewayResult.of(GatewayStatus.UNKNOWN, "Gateway error");
    }
}