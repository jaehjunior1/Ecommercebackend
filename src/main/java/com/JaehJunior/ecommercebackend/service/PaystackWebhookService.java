
package com.JaehJunior.ecommercebackend.service;

import com.JaehJunior.ecommercebackend.entity.Order;
import com.JaehJunior.ecommercebackend.entity.Payment;
import com.JaehJunior.ecommercebackend.exception.ResourceNotFoundException;
import com.JaehJunior.ecommercebackend.repository.OrderRepository;
import com.JaehJunior.ecommercebackend.repository.PaymentRepository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
public class PaystackWebhookService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final ObjectMapper objectMapper;
    private final String secretKey;

    public PaystackWebhookService(
            PaymentRepository paymentRepository,
            OrderRepository orderRepository,
            ObjectMapper objectMapper,
            @Value("${paystack.secret-key}") String secretKey) {

        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.objectMapper = objectMapper;
        this.secretKey = secretKey;
    }

    // VERIFY PAYSTACK WEBHOOK SIGNATURE
    private boolean verifySignature(
            String payload,
            String signature) {

        try {
            if (signature == null || signature.isBlank()) {
                return false;
            }

            Mac mac = Mac.getInstance("HmacSHA512");

            SecretKeySpec secretKeySpec =
                    new SecretKeySpec(
                            secretKey.getBytes(StandardCharsets.UTF_8),
                            "HmacSHA512"
                    );

            mac.init(secretKeySpec);

            byte[] expectedSignature = mac.doFinal(
                    payload.getBytes(StandardCharsets.UTF_8)
            );

            byte[] receivedSignature =
                    HexFormat.of().parseHex(signature);

            return MessageDigest.isEqual(
                    expectedSignature,
                    receivedSignature
            );

        } catch (Exception ex) {
            return false;
        }
    }

    // PROCESS PAYSTACK WEBHOOK
    @Transactional
    public void processWebhook(
            String payload,
            String signature) {

        // First verify the webhook is genuinely from Paystack
        if (!verifySignature(payload, signature)) {
            throw new IllegalArgumentException(
                    "Invalid Paystack webhook signature"
            );
        }

        try {
            JsonNode root = objectMapper.readTree(payload);

            String event = root.path("event").asText();

            // Process successful payment events only
            if (!"charge.success".equals(event)) {
                return;
            }

            JsonNode data = root.path("data");

            String reference =
                    data.path("reference").asText();

            long gatewayAmount =
                    data.path("amount").asLong(-1);

            String gatewayCurrency =
                    data.path("currency").asText();

            if (reference.isBlank() || gatewayAmount < 0) {
                throw new IllegalArgumentException(
                        "Invalid payment information in webhook"
                );
            }

            // Find the payment in our database
            Payment payment = paymentRepository
                    .findByReference(reference)
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Payment reference not found"
                            ));

            Order order = payment.getOrder();

            // Verify payment amount
            BigDecimal expectedAmount =
                    payment.getAmount().movePointRight(2);

            if (expectedAmount.compareTo(
                    BigDecimal.valueOf(gatewayAmount)) != 0) {

                throw new IllegalArgumentException(
                        "Webhook payment amount does not match"
                );
            }

            // Verify currency
            if (!"NGN".equals(gatewayCurrency) ||
                    !"NGN".equals(payment.getCurrency())) {

                throw new IllegalArgumentException(
                        "Webhook payment currency does not match"
                );
            }

            // Idempotency: ignore already processed payments
            if ("SUCCESS".equals(payment.getStatus())) {
                return;
            }

            // Record the successful payment
            payment.setStatus("SUCCESS");
            payment.setPaidAt(
                    java.time.LocalDateTime.now()
            );

            // Update order payment status
            if (!"PAID".equals(order.getPaymentStatus())) {
                order.setPaymentStatus("PAID");
            }

            paymentRepository.save(payment);
            orderRepository.save(order);

        } catch (IllegalArgumentException |
                 ResourceNotFoundException ex) {

            throw ex;

        } catch (Exception ex) {

            throw new IllegalStateException(
                    "Failed to process Paystack webhook",
                    ex
            );
        }
    }
}
