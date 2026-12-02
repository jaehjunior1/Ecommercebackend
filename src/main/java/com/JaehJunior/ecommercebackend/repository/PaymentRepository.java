package com.JaehJunior.ecommercebackend.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.JaehJunior.ecommercebackend.entity.Payment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByReference(String reference);

    List<Payment> findByOrderId(Long orderId);

    boolean existsByReference(String reference);

    boolean existsByOrderIdAndStatus(Long orderId, String status);

    // Customer payment history
    List<Payment> findByOrderUserEmailOrderByCreatedAtDesc(String email);

    // Find expired pending payments for an order
    List<Payment> findByOrderIdAndStatusAndCreatedAtBefore(
            Long orderId,
            String status,
            LocalDateTime dateTime
    );

    // Find all expired pending payments
    List<Payment> findByStatusAndCreatedAtBefore(
            String status,
            LocalDateTime dateTime
    );
}