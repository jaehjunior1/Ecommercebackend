
package com.JaehJunior.ecommercebackend.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;

import com.JaehJunior.ecommercebackend.entity.Order;
import com.JaehJunior.ecommercebackend.entity.OrderItem;
import com.JaehJunior.ecommercebackend.service.OrderService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    // PLACE ORDER
    @PostMapping
    public ResponseEntity<Order> placeOrder(
            Authentication authentication) {

        String email = authentication.getName();

        Order order = orderService.placeOrder(email);

        return ResponseEntity.status(HttpStatus.CREATED).body(order);
    }

    // GET CUSTOMER ORDERS
    @GetMapping
    public ResponseEntity<List<Order>> getCustomerOrders(
            Authentication authentication) {

        String email = authentication.getName();

        List<Order> orders =
                orderService.getCustomerOrders(email);

        return ResponseEntity.ok(orders);
    }

    // GET ITEMS IN A SPECIFIC ORDER
    @GetMapping("/{orderId}/items")
    public ResponseEntity<List<OrderItem>> getOrderItems(
            @PathVariable Long orderId,
            Authentication authentication) {

        String email = authentication.getName();

        List<OrderItem> items =
                orderService.getOrderItems(email, orderId);

        return ResponseEntity.ok(items);
    }

    // UPDATE ORDER STATUS - ADMIN ONLY
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{orderId}/status")
    public ResponseEntity<Order> updateOrderStatus(
            @PathVariable Long orderId,
            @RequestBody Map<String, String> request) {

        String status = request.get("status");

        Order updatedOrder =
                orderService.updateOrderStatus(orderId, status);

        return ResponseEntity.ok(updatedOrder);
    }

    // CANCEL CUSTOMER ORDER
    @PutMapping("/{orderId}/cancel")
    public ResponseEntity<Order> cancelOrder(
            @PathVariable Long orderId,
            Authentication authentication) {

        String email = authentication.getName();

        Order cancelledOrder =
                orderService.cancelOrder(email, orderId);

        return ResponseEntity.ok(cancelledOrder);
    }
}
