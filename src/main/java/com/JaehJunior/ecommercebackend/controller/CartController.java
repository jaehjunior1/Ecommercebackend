
package com.JaehJunior.ecommercebackend.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;

import com.JaehJunior.ecommercebackend.entity.Cart;
import com.JaehJunior.ecommercebackend.service.CartService;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    // ADD PRODUCT TO CART
    @PostMapping("/add/{productId}")
    public ResponseEntity<Cart> addToCart(
            @PathVariable Long productId,
            @RequestParam Integer quantity,
            Authentication authentication) {

        String email = authentication.getName();

        Cart cart = cartService.addToCart(
                email, productId, quantity);

        return ResponseEntity.status(HttpStatus.CREATED).body(cart);
    }

    // VIEW CUSTOMER CART
    @GetMapping
    public ResponseEntity<Cart> getCart(Authentication authentication) {

        String email = authentication.getName();

        return ResponseEntity.ok(cartService.getCart(email));
    }

    // UPDATE CART ITEM QUANTITY
    @PutMapping("/update/{itemId}")
    public ResponseEntity<Cart> updateCartItem(
            @PathVariable Long itemId,
            @RequestParam Integer quantity,
            Authentication authentication) {

        String email = authentication.getName();

        Cart cart = cartService.updateCartItem(
                email, itemId, quantity);

        return ResponseEntity.ok(cart);
    }

    // REMOVE ITEM FROM CART
    @DeleteMapping("/remove/{itemId}")
    public ResponseEntity<Cart> removeFromCart(
            @PathVariable Long itemId,
            Authentication authentication) {

        String email = authentication.getName();

        Cart cart = cartService.removeFromCart(email, itemId);

        return ResponseEntity.ok(cart);
    }

    // CALCULATE CART TOTAL
    @GetMapping("/total")
    public ResponseEntity<BigDecimal> getCartTotal(
            Authentication authentication) {

        String email = authentication.getName();

        BigDecimal total = cartService.calculateCartTotal(email);

        return ResponseEntity.ok(total);
    }
}
