
package com.JaehJunior.ecommercebackend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.JaehJunior.ecommercebackend.entity.Cart;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByUserId(Long userId);
}
