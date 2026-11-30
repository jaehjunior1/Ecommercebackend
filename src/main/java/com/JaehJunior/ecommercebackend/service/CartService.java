
package com.JaehJunior.ecommercebackend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.JaehJunior.ecommercebackend.entity.Cart;
import com.JaehJunior.ecommercebackend.entity.CartItem;
import com.JaehJunior.ecommercebackend.entity.Product;
import com.JaehJunior.ecommercebackend.entity.User;

import com.JaehJunior.ecommercebackend.repository.CartRepository;
import com.JaehJunior.ecommercebackend.repository.CartItemRepository;
import com.JaehJunior.ecommercebackend.repository.ProductRepository;
import com.JaehJunior.ecommercebackend.repository.UserRepository;

import com.JaehJunior.ecommercebackend.exception.ResourceNotFoundException;

import java.math.BigDecimal;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public CartService(
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            ProductRepository productRepository,
            UserRepository userRepository) {

        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    // FIND EXISTING CART OR CREATE A NEW ONE
    private Cart getOrCreateCart(String email) {

        User user = userRepository.findByEmail(email);

        if (user == null) {
            throw new ResourceNotFoundException("User not found");
        }

        return cartRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    Cart cart = new Cart();
                    cart.setUser(user);
                    return cartRepository.save(cart);
                });
    }

    // ADD PRODUCT TO CART
    @Transactional
    public Cart addToCart(String email, Long productId, Integer quantity) {

        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be greater than zero");
        }

        Cart cart = getOrCreateCart(email);

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Product not found"));

        CartItem existingItem = cartItemRepository
                .findByCartIdAndProductId(cart.getId(), productId)
                .orElse(null);

        int newQuantity = quantity;

        if (existingItem != null) {
            newQuantity += existingItem.getQuantity();
        }

        if (product.getQuantity() < newQuantity) {
            throw new IllegalArgumentException(
                    "Insufficient product stock");
        }

        if (existingItem != null) {
            existingItem.setQuantity(newQuantity);
            cartItemRepository.save(existingItem);
        } else {
            CartItem cartItem = new CartItem();
            cartItem.setCart(cart);
            cartItem.setProduct(product);
            cartItem.setQuantity(quantity);

            cart.getCartItems().add(cartItem);
            cartItemRepository.save(cartItem);
        }

        return cartRepository.findById(cart.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Cart not found"));
    }

    // GET CUSTOMER CART
    public Cart getCart(String email) {
        return getOrCreateCart(email);
    }

    // UPDATE CART ITEM QUANTITY
    @Transactional
    public Cart updateCartItem(
            String email, Long itemId, Integer quantity) {

        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be greater than zero");
        }

        Cart cart = getOrCreateCart(email);

        CartItem item = cartItemRepository.findById(itemId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Cart item not found"));

        if (!item.getCart().getId().equals(cart.getId())) {
            throw new ResourceNotFoundException("Cart item not found");
        }

        if (item.getProduct().getQuantity() < quantity) {
            throw new IllegalArgumentException(
                    "Insufficient product stock");
        }

        item.setQuantity(quantity);
        cartItemRepository.save(item);

        return cart;
    }

    // REMOVE PRODUCT FROM CART
    @Transactional
    public Cart removeFromCart(String email, Long itemId) {

        Cart cart = getOrCreateCart(email);

        CartItem item = cartItemRepository.findById(itemId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Cart item not found"));

        if (!item.getCart().getId().equals(cart.getId())) {
            throw new ResourceNotFoundException("Cart item not found");
        }

        cart.getCartItems().remove(item);
        cartItemRepository.delete(item);

        return cart;
    }

    // CALCULATE CART TOTAL
    @Transactional
    public BigDecimal calculateCartTotal(String email) {

        Cart cart = getOrCreateCart(email);

        BigDecimal total = BigDecimal.ZERO;

        for (CartItem item : cart.getCartItems()) {

            BigDecimal price = BigDecimal.valueOf(
                    item.getProduct().getPrice()
            );

            BigDecimal subtotal = price.multiply(
                    BigDecimal.valueOf(item.getQuantity())
            );

            total = total.add(subtotal);
        }

        return total;
    }
}
