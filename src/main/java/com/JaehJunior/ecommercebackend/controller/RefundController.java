
package com.JaehJunior.ecommercebackend.controller;

import com.JaehJunior.ecommercebackend.service.RefundService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/refunds")
public class RefundController {

    private final RefundService refundService;

    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    // CUSTOMER REQUESTS A REFUND
    @PostMapping("/request/{paymentId}")
    public ResponseEntity<Map<String, Object>> requestRefund(
            @PathVariable Long paymentId,
            @RequestBody Map<String, Object> request,
            Authentication authentication) {

        String email = authentication.getName();

        BigDecimal amount = new BigDecimal(
                String.valueOf(request.get("amount"))
        );

        String reason = String.valueOf(request.get("reason"));

        return ResponseEntity.ok(
                refundService.requestRefund(
                        email,
                        paymentId,
                        amount,
                        reason
                )
        );
    }

    // CUSTOMER VIEWS REFUND HISTORY
    @GetMapping("/history")
    public ResponseEntity<List<Map<String, Object>>> getRefundHistory(
            Authentication authentication) {

        String email = authentication.getName();

        return ResponseEntity.ok(
                refundService.getRefundHistory(email)
        );
    }

    // ADMIN VIEWS REFUND REQUESTS
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin")
    public ResponseEntity<List<Map<String, Object>>> getRefundsByStatus(
            @RequestParam(defaultValue = "REQUESTED") String status) {

        return ResponseEntity.ok(
                refundService.getRefundsByStatus(status)
        );
    }

    // ADMIN APPROVES A REFUND
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{refundId}/approve")
    public ResponseEntity<Map<String, Object>> approveRefund(
            @PathVariable Long refundId) {

        return ResponseEntity.ok(
                refundService.approveRefund(refundId)
        );
    }

    // ADMIN REJECTS A REFUND
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{refundId}/reject")
    public ResponseEntity<Map<String, Object>> rejectRefund(
            @PathVariable Long refundId) {

        return ResponseEntity.ok(
                refundService.rejectRefund(refundId)
        );
    }
}
