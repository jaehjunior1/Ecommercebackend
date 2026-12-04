package com.JaehJunior.ecommercebackend.repository;

import com.JaehJunior.ecommercebackend.entity.Refund;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    Optional<Refund> findByReference(String reference);

    List<Refund> findByPaymentIdOrderByCreatedAtDesc(Long paymentId);

    List<Refund> findByPaymentOrderUserEmailOrderByCreatedAtDesc(
            String email
    );

    List<Refund> findByStatus(String status);

    @Query("""
        SELECT COALESCE(SUM(r.amount), 0)
        FROM Refund r
        WHERE r.payment.id = :paymentId
        AND r.status IN :statuses
    """)
    BigDecimal calculateRefundedAmount(
            @Param("paymentId") Long paymentId,
            @Param("statuses") Collection<String> statuses
    );

    @Query("""
        SELECT r
        FROM Refund r
        WHERE r.payment.reference = :paymentReference
        AND r.amount = :amount
        AND r.status IN :statuses
        ORDER BY r.createdAt DESC
    """)
    List<Refund> findMatchingRefunds(
            @Param("paymentReference") String paymentReference,
            @Param("amount") BigDecimal amount,
            @Param("statuses") Collection<String> statuses
    );
}