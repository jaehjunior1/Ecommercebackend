
package com.JaehJunior.ecommercebackend.service;

import com.JaehJunior.ecommercebackend.entity.Order;
import com.JaehJunior.ecommercebackend.entity.Payment;
import com.JaehJunior.ecommercebackend.entity.Refund;
import com.JaehJunior.ecommercebackend.exception.ResourceNotFoundException;
import com.JaehJunior.ecommercebackend.repository.OrderRepository;
import com.JaehJunior.ecommercebackend.repository.PaymentRepository;
import com.JaehJunior.ecommercebackend.repository.RefundRepository;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class RefundService {

    private final RestClient paystackRestClient;
    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;

    private static final Set<String> RESERVED_STATUSES = Set.of(
            "REQUESTED",
            "PENDING",
            "PROCESSING",
            "NEEDS-ATTENTION",
            "PROCESSED"
    );

    public RefundService(
            @Qualifier("paystackRestClient") RestClient paystackRestClient,
            RefundRepository refundRepository,
            PaymentRepository paymentRepository,
            OrderRepository orderRepository) {

        this.paystackRestClient = paystackRestClient;
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
    }

    // CUSTOMER REQUESTS A FULL OR PARTIAL REFUND
    @Transactional
    public Map<String, Object> requestRefund(
            String email,
            Long paymentId,
            BigDecimal amount,
            String reason) {

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Payment not found"));

        Order order = orderRepository.findByIdForUpdate(
                payment.getOrder().getId()
        ).orElseThrow(() ->
                new ResourceNotFoundException("Order not found"));

        if (!order.getUser().getEmail().equals(email)) {
            throw new ResourceNotFoundException("Payment not found");
        }

        if (!"SUCCESS".equals(payment.getStatus())) {
            throw new IllegalArgumentException(
                    "Only successful payments can be refunded");
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Refund amount must be greater than zero");
        }

        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new IllegalArgumentException(
                    "Reason is required and must not exceed 500 characters");
        }

        BigDecimal alreadyReserved =
                refundRepository.calculateRefundedAmount(
                        paymentId,
                        RESERVED_STATUSES
                );

        if (alreadyReserved == null) {
            alreadyReserved = BigDecimal.ZERO;
        }

        BigDecimal remainingAmount =
                payment.getAmount().subtract(alreadyReserved);

        if (amount.compareTo(remainingAmount) > 0) {
            throw new IllegalArgumentException(
                    "Refund amount exceeds the remaining refundable balance: "
                            + remainingAmount);
        }

        Refund refund = new Refund();

        refund.setPayment(payment);
        refund.setReference("RF-" + UUID.randomUUID());
        refund.setAmount(amount);
        refund.setReason(reason.trim());
        refund.setStatus("REQUESTED");

        refundRepository.save(refund);

        return refundResult(refund);
    }

    // ADMIN APPROVES A REFUND AND SENDS IT TO PAYSTACK
    @Transactional
    public Map<String, Object> approveRefund(Long refundId) {

        Refund refund = refundRepository.findById(refundId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Refund not found"));

        Payment payment = refund.getPayment();

        orderRepository.findByIdForUpdate(
                payment.getOrder().getId()
        ).orElseThrow(() ->
                new ResourceNotFoundException("Order not found"));

        refund = refundRepository.findById(refundId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Refund not found"));

        if (!"REQUESTED".equals(refund.getStatus())) {
            throw new IllegalArgumentException(
                    "Only requested refunds can be approved");
        }

        BigDecimal alreadyReserved =
                refundRepository.calculateRefundedAmount(
                        payment.getId(),
                        RESERVED_STATUSES
                );

        if (alreadyReserved == null) {
            alreadyReserved = BigDecimal.ZERO;
        }

        if (alreadyReserved.compareTo(payment.getAmount()) > 0) {
            throw new IllegalArgumentException(
                    "Refund exceeds the remaining refundable balance");
        }

        Map<String, Object> request = new HashMap<>();

        request.put("transaction", payment.getReference());
        request.put(
                "amount",
                refund.getAmount().movePointRight(2).longValueExact()
        );
        request.put("currency", payment.getCurrency());
        request.put("customer_note", refund.getReason());
        request.put("merchant_note", "Approved customer refund");
        request.put("reference", refund.getReference());

        Map<?, ?> response = paystackRestClient
                .post()
                .uri("/refund")
                .body(request)
                .retrieve()
                .body(Map.class);

        if (response == null ||
                !Boolean.TRUE.equals(response.get("status"))) {
            throw new IllegalStateException(
                    "Paystack could not initialize the refund");
        }

        Object dataObject = response.get("data");

        if (!(dataObject instanceof Map<?, ?> data)) {
            throw new IllegalStateException(
                    "Invalid refund response from Paystack");
        }

        Object gatewayId = data.get("id");
        Object gatewayStatus = data.get("status");

        if (gatewayStatus == null) {
            throw new IllegalStateException(
                    "Paystack did not return a refund status");
        }

        if (gatewayId != null) {
            refund.setGatewayRefundId(String.valueOf(gatewayId));
        }

        refund.setStatus(
                normalizeGatewayStatus(String.valueOf(gatewayStatus))
        );

        refundRepository.save(refund);

        return refundResult(refund);
    }

    // ADMIN REJECTS A REFUND REQUEST
    @Transactional
    public Map<String, Object> rejectRefund(Long refundId) {

        Refund refund = refundRepository.findById(refundId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Refund not found"));

        if (!"REQUESTED".equals(refund.getStatus())) {
            throw new IllegalArgumentException(
                    "Only requested refunds can be rejected");
        }

        refund.setStatus("REJECTED");

        refundRepository.save(refund);

        return refundResult(refund);
    }

    // CUSTOMER VIEWS THEIR REFUND HISTORY
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRefundHistory(String email) {

        return refundRepository
                .findByPaymentOrderUserEmailOrderByCreatedAtDesc(email)
                .stream()
                .map(this::refundResult)
                .toList();
    }

    // ADMIN VIEWS REFUND REQUESTS BY STATUS
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRefundsByStatus(String status) {

        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException(
                    "Refund status is required");
        }

        return refundRepository.findByStatus(
                status.trim().toUpperCase()
        ).stream()
                .map(this::refundResult)
                .toList();
    }

    // FORMAT REFUND RESPONSE
    private Map<String, Object> refundResult(Refund refund) {

        Map<String, Object> result = new HashMap<>();

        result.put("refundId", refund.getId());
        result.put("reference", refund.getReference());
        result.put("paymentId", refund.getPayment().getId());
        result.put("paymentReference", refund.getPayment().getReference());
        result.put("orderId", refund.getPayment().getOrder().getId());
        result.put("amount", refund.getAmount());
        result.put("currency", refund.getPayment().getCurrency());
        result.put("reason", refund.getReason());
        result.put("status", refund.getStatus());
        result.put("gatewayRefundId", refund.getGatewayRefundId());
        result.put("createdAt", refund.getCreatedAt());
        result.put("processedAt", refund.getProcessedAt());

        return result;
    }

    // CONVERT PAYSTACK STATUS TO OUR DATABASE FORMAT
    private String normalizeGatewayStatus(String status) {
        return status.toUpperCase().replace('_', '-');
    }
}
