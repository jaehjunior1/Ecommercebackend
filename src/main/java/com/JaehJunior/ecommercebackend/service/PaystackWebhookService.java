package com.JaehJunior.ecommercebackend.service;

import com.JaehJunior.ecommercebackend.entity.Order;
import com.JaehJunior.ecommercebackend.entity.Payment;
import com.JaehJunior.ecommercebackend.entity.Refund;
import com.JaehJunior.ecommercebackend.exception.ResourceNotFoundException;
import com.JaehJunior.ecommercebackend.repository.OrderRepository;
import com.JaehJunior.ecommercebackend.repository.PaymentRepository;
import com.JaehJunior.ecommercebackend.repository.RefundRepository;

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
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

@Service
public class PaystackWebhookService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final RefundRepository refundRepository;
    private final ObjectMapper objectMapper;
    private final String secretKey;

    private static final Set<String> MATCHABLE_REFUND_STATUSES = Set.of(
            "REQUESTED",
            "PENDING",
            "PROCESSING",
            "NEEDS-ATTENTION",
            "PROCESSED",
            "FAILED"
    );

    public PaystackWebhookService(
            PaymentRepository paymentRepository,
            OrderRepository orderRepository,
            RefundRepository refundRepository,
            ObjectMapper objectMapper,
            @Value("${paystack.secret-key}") String secretKey) {

        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.refundRepository = refundRepository;
        this.objectMapper = objectMapper;
        this.secretKey = secretKey;
    }

    // VERIFY PAYSTACK WEBHOOK SIGNATURE
    private boolean verifySignature(
            String payload,
            String signature) {

        try {
            if (payload == null ||
                    signature == null ||
                    signature.isBlank()) {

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

    // MAIN WEBHOOK PROCESSOR
    @Transactional
    public void processWebhook(
            String payload,
            String signature) {

        if (!verifySignature(payload, signature)) {
            throw new IllegalArgumentException(
                    "Invalid Paystack webhook signature"
            );
        }

        try {
            JsonNode root = objectMapper.readTree(payload);

            String event = root.path("event").asText("");

            JsonNode data = root.path("data");

            if ("charge.success".equals(event)) {

                processSuccessfulCharge(data);

            } else if (event.startsWith("refund.")) {

                processRefundEvent(event, data);

            }

            // Other Paystack events are ignored for now.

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

    // PROCESS SUCCESSFUL PAYMENT
    private void processSuccessfulCharge(JsonNode data) {

        String reference =
                data.path("reference").asText("");

        String gatewayStatus =
                data.path("status").asText("");

        long gatewayAmount =
                data.path("amount").asLong(-1);

        String gatewayCurrency =
                data.path("currency").asText("");

        if (reference.isBlank() ||
                !"success".equalsIgnoreCase(gatewayStatus) ||
                gatewayAmount <= 0) {

            throw new IllegalArgumentException(
                    "Invalid payment information in webhook"
            );
        }

        Payment payment = paymentRepository
                .findByReference(reference)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Payment reference not found"
                        ));

        Long orderId = payment.getOrder().getId();

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Order not found"
                        ));

        BigDecimal expectedAmount =
                payment.getAmount().movePointRight(2);

        if (expectedAmount.compareTo(
                BigDecimal.valueOf(gatewayAmount)) != 0) {

            throw new IllegalArgumentException(
                    "Webhook payment amount does not match"
            );
        }

        if (!"NGN".equals(gatewayCurrency) ||
                !"NGN".equals(payment.getCurrency())) {

            throw new IllegalArgumentException(
                    "Webhook payment currency does not match"
            );
        }

        // Ignore duplicate successful payment notifications.
        if ("SUCCESS".equals(payment.getStatus())) {
            return;
        }

        payment.setStatus("SUCCESS");
        payment.setPaidAt(LocalDateTime.now());

        /*
         * A successful charge must be recorded even if the order
         * was cancelled or another payment already paid the order.
         *
         * In those situations, do not change the order payment
         * status. The payment can be reviewed and refunded separately.
         */
        if ("CANCELLED".equals(order.getStatus()) ||
                "PAID".equals(order.getPaymentStatus())) {

            paymentRepository.save(payment);
            return;
        }

        order.setPaymentStatus("PAID");

        paymentRepository.save(payment);
        orderRepository.save(order);
    }

    // PROCESS PAYSTACK REFUND EVENTS
    private void processRefundEvent(
            String event,
            JsonNode data) {

        String gatewayStatus =
                normalizeGatewayStatus(
                        data.path("status").asText("")
                );

        if (gatewayStatus.isBlank()) {
            gatewayStatus = event
                    .substring("refund.".length())
                    .toUpperCase()
                    .replace('_', '-');
        }

        if (!MATCHABLE_REFUND_STATUSES.contains(gatewayStatus) ||
                "REQUESTED".equals(gatewayStatus)) {

            throw new IllegalArgumentException(
                    "Unsupported Paystack refund status"
            );
        }

        String transactionReference =
                data.path("transaction_reference").asText("");

        String refundReference =
                data.path("refund_reference").asText("");

        String gatewayCurrency =
                data.path("currency").asText("");

        BigDecimal gatewayAmount;

        try {
            gatewayAmount = new BigDecimal(
                    data.path("amount").asText("")
            );
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(
                    "Invalid refund amount in webhook"
            );
        }

        if (transactionReference.isBlank() ||
                gatewayAmount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalArgumentException(
                    "Invalid refund information in webhook"
            );
        }

        if (!"NGN".equals(gatewayCurrency)) {
            throw new IllegalArgumentException(
                    "Refund currency does not match"
            );
        }

        /*
         * Paystack sends refund_reference as null in some events.
         * Prefer our refund reference whenever Paystack provides it.
         */
        Refund refund;

        if (!refundReference.isBlank()) {

            refund = refundRepository
                    .findByReference(refundReference)
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Refund reference not found"
                            ));

        } else {

            refund = findRefundWithoutReference(
                    transactionReference,
                    gatewayAmount
            );
        }

        Payment payment = refund.getPayment();

        // Confirm the original transaction belongs to this refund.
        if (!payment.getReference().equals(transactionReference)) {
            throw new IllegalArgumentException(
                    "Refund transaction reference does not match"
            );
        }

        // Paystack sends refund amounts in kobo.
        BigDecimal expectedAmount =
                refund.getAmount().movePointRight(2);

        if (expectedAmount.compareTo(gatewayAmount) != 0) {
            throw new IllegalArgumentException(
                    "Refund amount does not match"
            );
        }

        if (!gatewayCurrency.equals(payment.getCurrency())) {
            throw new IllegalArgumentException(
                    "Refund currency does not match payment currency"
            );
        }

        // A completed refund must never move backwards.
        if ("PROCESSED".equals(refund.getStatus())) {
            return;
        }

        refund.setStatus(gatewayStatus);

        if ("PROCESSED".equals(gatewayStatus)) {

            if (refund.getProcessedAt() == null) {
                refund.setProcessedAt(LocalDateTime.now());
            }
        }

        // Save the updated refund status.
        refundRepository.save(refund);
    }

    // FIND REFUND WHEN PAYSTACK DOES NOT PROVIDE REFUND REFERENCE
    private Refund findRefundWithoutReference(
            String transactionReference,
            BigDecimal gatewayAmount) {

        BigDecimal amountInNaira =
                gatewayAmount.movePointLeft(2);

        List<Refund> matchingRefunds =
                refundRepository.findMatchingRefunds(
                        transactionReference,
                        amountInNaira,
                        MATCHABLE_REFUND_STATUSES
                );

        if (matchingRefunds.isEmpty()) {
            throw new ResourceNotFoundException(
                    "Matching refund not found"
            );
        }

        if (matchingRefunds.size() > 1) {
            throw new IllegalStateException(
                    "Multiple refunds match this webhook. " +
                    "Refund reference is required to identify the correct one."
            );
        }

        return matchingRefunds.get(0);
    }

    // NORMALIZE PAYSTACK STATUS
    private String normalizeGatewayStatus(String status) {

        if (status == null || status.isBlank()) {
            return "";
        }

        return status.trim()
                .toUpperCase()
                .replace('_', '-')
                .replace(' ', '-');
    }
}