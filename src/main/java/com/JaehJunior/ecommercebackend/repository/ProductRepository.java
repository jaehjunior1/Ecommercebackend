
package com.JaehJunior.ecommercebackend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.JaehJunior.ecommercebackend.entity.Product;

import java.math.BigDecimal;
import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long> {

    // SEARCH PRODUCTS BY NAME
    List<Product> findByNameContainingIgnoreCase(String name);

    // FILTER BY CATEGORY
    List<Product> findByCategoryId(Long categoryId);

    // FILTER BY PRICE RANGE
    List<Product> findByPriceBetween(BigDecimal minPrice, BigDecimal maxPrice);

    // SEARCH BY NAME AND CATEGORY
    @Query("SELECT p FROM Product p WHERE " +
           "LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "AND p.category.id = :categoryId")
    List<Product> searchByNameAndCategory(
            @Param("keyword") String keyword,
            @Param("categoryId") Long categoryId);
}
