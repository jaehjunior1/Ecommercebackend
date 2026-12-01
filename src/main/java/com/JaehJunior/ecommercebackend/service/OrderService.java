
package com.JaehJunior.ecommercebackend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.JaehJunior.ecommercebackend.entity.*;
import com.JaehJunior.ecommercebackend.repository.*;
import com.JaehJunior.ecommercebackend.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    public OrderService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            UserRepository userRepository,
            ProductRepository productRepository) {

        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }

    // PLACE ORDER
    @Transactional
    public Order placeOrder(String email) {

        User user = userRepository.findByEmail(email);

        if (user == null) {
            throw new ResourceNotFoundException("User not found");
        }

        Cart cart = cartRepository.findByUserId(user.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Cart not found"));

        List<CartItem> cartItems =
                cartItemRepository.findByCartId(cart.getId());

        if (cartItems.isEmpty()) {
            throw new IllegalArgumentException("Your cart is empty");
        }

        BigDecimal totalAmount = BigDecimal.ZERO;

        for (CartItem item : cartItems) {

            BigDecimal price = BigDecimal.valueOf(
                    item.getProduct().getPrice()
            );

            BigDecimal subtotal = price.multiply(
                    BigDecimal.valueOf(item.getQuantity())
            );

            totalAmount = totalAmount.add(subtotal);
        }

        Order order = new Order();
        order.setUser(user);
        order.setTotalAmount(totalAmount);
        order.setStatus("PENDING");

        Order savedOrder = orderRepository.save(order);

        for (CartItem item : cartItems) {

            Product product = item.getProduct();

            if (product.getQuantity() < item.getQuantity()) {
                throw new IllegalArgumentException(
                        "Insufficient stock for product: "
                                + product.getName()
                );
            }

            OrderItem orderItem = new OrderItem();

            orderItem.setOrder(savedOrder);
            orderItem.setProduct(product);
            orderItem.setQuantity(item.getQuantity());
            orderItem.setPrice(
                    BigDecimal.valueOf(product.getPrice())
            );

            orderItemRepository.save(orderItem);

            product.setQuantity(
                    product.getQuantity() - item.getQuantity()
            );

            productRepository.save(product);
        }

        cartItemRepository.deleteAll(cartItems);
        cart.getCartItems().clear();

        return savedOrder;
    }

    // GET CUSTOMER ORDERS
    public List<Order> getCustomerOrders(String email) {

        User user = userRepository.findByEmail(email);

        if (user == null) {
            throw new ResourceNotFoundException("User not found");
        }

        return orderRepository.findByUserId(user.getId());
    }

    // GET ORDER ITEMS
    public List<OrderItem> getOrderItems(String email, Long orderId) {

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

        return orderItemRepository.findByOrderId(orderId);
    }

    // UPDATE ORDER STATUS
    @Transactional
    public Order updateOrderStatus(Long orderId, String status) {

        Set<String> validStatuses = Set.of(
                "PENDING",
                "PROCESSING",
                "SHIPPED",
                "DELIVERED"
        );

        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException(
                    "Order status is required"
            );
        }

        String newStatus = status.toUpperCase();

        if (!validStatuses.contains(newStatus)) {
            throw new IllegalArgumentException(
                    "Invalid order status"
            );
        }

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Order not found"));

        order.setStatus(newStatus);

        return orderRepository.save(order);
    }

    // CANCEL ORDER AND RESTORE PRODUCT STOCK
    @Transactional
    public Order cancelOrder(String email, Long orderId) {

        User user = userRepository.findByEmail(email);

        if (user == null) {
            throw new ResourceNotFoundException("User not found");
        }

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Order not found"));

        // Ensure the customer owns this order
        if (!order.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Order not found");
        }

        // Only pending or processing orders can be cancelled
        if (!order.getStatus().equals("PENDING")
                && !order.getStatus().equals("PROCESSING")) {

            throw new IllegalArgumentException(
                    "This order cannot be cancelled"
            );
        }

        List<OrderItem> orderItems =
                orderItemRepository.findByOrderId(orderId);

        // Restore the stock for every purchased product
        for (OrderItem item : orderItems) {

            Product product = item.getProduct();

            product.setQuantity(
                    product.getQuantity() + item.getQuantity()
            );

            productRepository.save(product);
        }

        // Update order status
        order.setStatus("CANCELLED");

        return orderRepository.save(order);
    }
}
