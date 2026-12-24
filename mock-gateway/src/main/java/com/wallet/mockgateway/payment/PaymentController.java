package com.wallet.mockgateway.payment;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/mock/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/charge")
    public ChargeResponse charge(@Valid @RequestBody ChargeRequest request) {
        return paymentService.charge(request);
    }

    @GetMapping("/{gatewayRef}")
    public PaymentStatusResponse status(@PathVariable String gatewayRef) {
        return paymentService.getStatus(gatewayRef);
    }
    
    @GetMapping("/by-order/{orderId}")
    public PaymentStatusResponse statusByOrder(@PathVariable String orderId) {
        return paymentService.getStatusByOrderId(orderId);
    }
    
}