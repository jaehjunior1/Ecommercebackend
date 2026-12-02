
package com.JaehJunior.ecommercebackend.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.JaehJunior.ecommercebackend.entity.Order;
import com.JaehJunior.ecommercebackend.entity.Payment;
import com.JaehJunior.ecommercebackend.entity.User;

import com.JaehJunior.ecommercebackend.repository.OrderRepository;
import com.JaehJunior.ecommercebackend.repository.PaymentRepository;
import com.JaehJunior.ecommercebackend.repository.UserRepository;

import com.JaehJunior.ecommercebackend.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger logger =
            LoggerFactory.getLogger(PaymentService.class);

    private final RestClient paystackRestClient;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final String callbackUrl;

    public PaymentService(
            @Qualifier("paystackRestClient") RestClient paystackRestClient,
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            @Value("${paystack.callback-url}") String callbackUrl) {

        this.paystackRestClient = paystackRestClient;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.callbackUrl = callbackUrl;
    }

    // INITIALIZE PAYMENT
    public Map<String, Object> initializePayment(
            String email,
            Long orderId) {

        User user = userRepository.findByEmail(email);

        if (user == null) {
            throw new ResourceNotFoundException("User not found");
        }

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Order not found"));

        if (!order.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Order not found");
        }

        if ("CANCELLED".equals(order.getStatus())) {
            throw new IllegalArgumentException(
                    "Cannot pay for a cancelled order");
        }

        if ("PAID".equals(order.getPaymentStatus())) {
            throw new IllegalArgumentException(
                    "This order has already been paid");
        }

        // Prevent multiple pending payments
        if (paymentRepository.existsByOrderIdAndStatus(
                orderId, "PENDING")) {

            throw new IllegalArgumentException(
                    "A payment is already pending for this order");
        }

        long amountInKobo = order.getTotalAmount()
                .movePointRight(2)
                .longValueExact();

        if (amountInKobo <= 0) {
            throw new IllegalArgumentException(
                    "Invalid payment amount");
        }

        String reference = "PAY-" + UUID.randomUUID();

        Payment payment = new Payment();

        payment.setOrder(order);
        payment.setReference(reference);
        payment.setAmount(order.getTotalAmount());
        payment.setCurrency("NGN");
        payment.setStatus("PENDING");

        paymentRepository.save(payment);

        Map<String, Object> request = new HashMap<>();

        request.put("email", user.getEmail());
        request.put("amount", amountInKobo);
        request.put("reference", reference);
        request.put("callback_url", callbackUrl);

        Map response = paystackRestClient
                .post()
                .uri("/transaction/initialize")
                .body(request)
                .retrieve()
                .body(Map.class);

        if (response == null ||
                !Boolean.TRUE.equals(response.get("status"))) {

            throw new IllegalStateException(
                    "Paystack payment initialization failed");
        }

        Object dataObject = response.get("data");

        if (!(dataObject instanceof Map<?, ?> data)) {
            throw new IllegalStateException(
                    "Invalid response received from Paystack");
        }

        Object authorizationUrl = data.get("authorization_url");

        if (!(authorizationUrl instanceof String)) {
            throw new IllegalStateException(
                    "Paystack checkout URL was not returned");
        }

        Map<String, Object> result = new HashMap<>();

        result.put("reference", reference);
        result.put("authorizationUrl", authorizationUrl);
        result.put("amount", order.getTotalAmount());
        result.put("currency", "NGN");
        result.put("status", "PENDING");

        return result;
    }

    // VERIFY PAYMENT WITH PAYSTACK
    @Transactional
    public Map<String, Object> verifyPayment(
            String email,
            String reference) {

        Payment payment = paymentRepository.findByReference(reference)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Payment reference not found"));

        Order order = payment.getOrder();

        if (!order.getUser().getEmail().equals(email)) {
            throw new ResourceNotFoundException(
                    "Payment reference not found");
        }

        if ("SUCCESS".equals(payment.getStatus())) {
            return verificationResult(payment, order);
        }

        Map response = paystackRestClient
                .get()
                .uri("/transaction/verify/{reference}", reference)
                .retrieve()
                .body(Map.class);

        if (response == null ||
                !Boolean.TRUE.equals(response.get("status"))) {

            throw new IllegalStateException(
                    "Could not verify payment with Paystack");
        }

        Object dataObject = response.get("data");

        if (!(dataObject instanceof Map<?, ?> data)) {
            throw new IllegalStateException(
                    "Invalid verification response from Paystack");
        }

        updatePaymentFromGateway(payment, order, data);

        return verificationResult(payment, order);
    }

    // UPDATE PAYMENT USING PAYSTACK RESPONSE
    private void updatePaymentFromGateway(
            Payment payment,
            Order order,
            Map<?, ?> data) {

        String gatewayReference =
                String.valueOf(data.get("reference"));

        String gatewayStatus =
                String.valueOf(data.get("status"));

        String gatewayCurrency =
                String.valueOf(data.get("currency"));

        Object gatewayAmountObject = data.get("amount");

        if (!(gatewayAmountObject instanceof Number gatewayAmount)) {
            throw new IllegalStateException(
                    "Invalid payment amount from Paystack");
        }

        long expectedAmount = payment.getAmount()
                .movePointRight(2)
                .longValueExact();

        if (!payment.getReference().equals(gatewayReference)) {
            throw new IllegalArgumentException(
                    "Payment reference does not match");
        }

        if (gatewayAmount.longValue() != expectedAmount) {
            throw new IllegalArgumentException(
                    "Payment amount does not match");
        }

        if (!"NGN".equals(gatewayCurrency) ||
                !"NGN".equals(payment.getCurrency())) {

            throw new IllegalArgumentException(
                    "Payment currency does not match");
        }

        if ("success".equalsIgnoreCase(gatewayStatus)) {

            payment.setStatus("SUCCESS");
            payment.setPaidAt(LocalDateTime.now());

            order.setPaymentStatus("PAID");

        } else if ("failed".equalsIgnoreCase(gatewayStatus)) {

            payment.setStatus("FAILED");

        } else if ("abandoned".equalsIgnoreCase(gatewayStatus)) {

            payment.setStatus("ABANDONED");
        }

        paymentRepository.save(payment);
        orderRepository.save(order);
    }

    // AUTOMATICALLY CHECK OLD PENDING PAYMENTS EVERY 5 MINUTES
    @Scheduled(fixedDelayString = "${payments.pending-cleanup-interval-ms:300000}")
    @Transactional
    public void checkExpiredPayments() {

        LocalDateTime expiryTime =
                LocalDateTime.now().minusMinutes(30);

        List<Payment> expiredPayments =
                paymentRepository.findByStatusAndCreatedAtBefore(
                        "PENDING",
                        expiryTime
                );

        for (Payment payment : expiredPayments) {

            try {

                Map response = paystackRestClient
                        .get()
                        .uri(
                            "/transaction/verify/{reference}",
                            payment.getReference()
                        )
                        .retrieve()
                        .body(Map.class);

                if (response == null ||
                        !Boolean.TRUE.equals(response.get("status"))) {
                    continue;
                }

                Object dataObject = response.get("data");

                if (!(dataObject instanceof Map<?, ?> data)) {
                    continue;
                }

                updatePaymentFromGateway(
                        payment,
                        payment.getOrder(),
                        data
                );

                logger.info(
                        "Checked expired payment: {} - Status: {}",
                        payment.getReference(),
                        payment.getStatus()
                );

            } catch (Exception ex) {

                logger.error(
                        "Could not check payment reference: {}",
                        payment.getReference(),
                        ex
                );
            }
        }
    }

    // GET CUSTOMER PAYMENT HISTORY
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPaymentHistory(String email) {

        List<Payment> payments =
                paymentRepository
                        .findByOrderUserEmailOrderByCreatedAtDesc(email);

        return payments.stream().map(payment -> {

            Map<String, Object> result = new HashMap<>();

            result.put("paymentId", payment.getId());
            result.put("reference", payment.getReference());
            result.put("amount", payment.getAmount());
            result.put("currency", payment.getCurrency());
            result.put("paymentStatus", payment.getStatus());
            result.put("orderId", payment.getOrder().getId());
            result.put("createdAt", payment.getCreatedAt());
            result.put("paidAt", payment.getPaidAt());

            return result;

        }).toList();
    }

    // PAYMENT VERIFICATION RESPONSE
    private Map<String, Object> verificationResult(
            Payment payment,
            Order order) {

        Map<String, Object> result = new HashMap<>();

        result.put("reference", payment.getReference());
        result.put("paymentStatus", payment.getStatus());
        result.put("orderId", order.getId());
        result.put("orderPaymentStatus", order.getPaymentStatus());
        result.put("amount", payment.getAmount());
        result.put("currency", payment.getCurrency());

        return result;
    }
}
