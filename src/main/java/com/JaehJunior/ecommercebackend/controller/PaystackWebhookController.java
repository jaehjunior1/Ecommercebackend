
package com.JaehJunior.ecommercebackend.controller;

import com.JaehJunior.ecommercebackend.service.PaystackWebhookService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/webhooks/paystack")
public class PaystackWebhookController {

    private final PaystackWebhookService webhookService;

    public PaystackWebhookController(
            PaystackWebhookService webhookService) {

        this.webhookService = webhookService;
    }

    // RECEIVE PAYSTACK WEBHOOK
    @PostMapping
    public ResponseEntity<String> receiveWebhook(
            @RequestBody String payload,
            @RequestHeader(
                    value = "x-paystack-signature",
                    required = false
            ) String signature) {

        webhookService.processWebhook(payload, signature);

        return ResponseEntity.ok(
                "Webhook processed successfully"
        );
    }
}
