package com.JaehJunior.ecommercebackend.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.http.ResponseEntity;

import com.JaehJunior.ecommercebackend.service.PaymentService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    // INITIALIZE PAYMENT
    @PostMapping("/initialize/{orderId}")
    public ResponseEntity<Map<String, Object>> initializePayment(
            @PathVariable Long orderId,
            Authentication authentication) {

        String email = authentication.getName();

        Map<String, Object> response =
                paymentService.initializePayment(email, orderId);

        return ResponseEntity.ok(response);
    }

    // VERIFY PAYMENT
    @GetMapping("/verify/{reference}")
    public ResponseEntity<Map<String, Object>> verifyPayment(
            @PathVariable String reference,
            Authentication authentication) {

        String email = authentication.getName();

        Map<String, Object> response =
                paymentService.verifyPayment(email, reference);

        return ResponseEntity.ok(response);
    }

    // GET CUSTOMER PAYMENT HISTORY
    @GetMapping("/history")
    public ResponseEntity<List<Map<String, Object>>> getPaymentHistory(
            Authentication authentication) {

        String email = authentication.getName();

        List<Map<String, Object>> payments =
                paymentService.getPaymentHistory(email);

        return ResponseEntity.ok(payments);
    }
}