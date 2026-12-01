package com.JaehJunior.ecommercebackend.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.JaehJunior.ecommercebackend.entity.Payment;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByReference(String reference);

    List<Payment> findByOrderId(Long orderId);

    boolean existsByReference(String reference);

    boolean existsByOrderIdAndStatus(Long orderId, String status);

    // Find all payments belonging to a customer
    List<Payment> findByOrderUserEmailOrderByCreatedAtDesc(String email);
}