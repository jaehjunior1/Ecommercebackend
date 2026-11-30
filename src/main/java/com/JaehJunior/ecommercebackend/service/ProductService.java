
package com.JaehJunior.ecommercebackend.service;

import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.JaehJunior.ecommercebackend.dto.ProductDTO;
import com.JaehJunior.ecommercebackend.entity.Product;
import com.JaehJunior.ecommercebackend.entity.Category;
import com.JaehJunior.ecommercebackend.exception.ResourceNotFoundException;
import com.JaehJunior.ecommercebackend.repository.ProductRepository;
import com.JaehJunior.ecommercebackend.repository.CategoryRepository;

import java.util.List;
import java.math.BigDecimal;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    // CREATE PRODUCT
    public Product createProduct(ProductDTO productDTO) {
        Product product = new Product();
        product.setName(productDTO.getName());
        product.setDescription(productDTO.getDescription());
        product.setPrice(productDTO.getPrice());
        product.setQuantity(productDTO.getQuantity());

        Category category = categoryRepository.findById(productDTO.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        product.setCategory(category);
        return productRepository.save(product);
    }

    // GET ALL PRODUCTS
    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    // GET ALL PRODUCTS WITH PAGINATION AND SORTING
    public Page<Product> getAllProducts(Pageable pageable) {
        return productRepository.findAll(pageable);
    }

    // GET PRODUCT BY ID
    public Product getProductById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    // DELETE PRODUCT
    public void deleteProduct(Long id) {
        Product product = getProductById(id);
        productRepository.delete(product);
    }

    // UPDATE PRODUCT
    public Product updateProduct(Long id, ProductDTO productDTO) {
        Product product = getProductById(id);

        Category category = categoryRepository.findById(productDTO.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        product.setName(productDTO.getName());
        product.setDescription(productDTO.getDescription());
        product.setPrice(productDTO.getPrice());
        product.setQuantity(productDTO.getQuantity());
        product.setCategory(category);

        return productRepository.save(product);
    }

    // SEARCH PRODUCTS BY NAME
    public List<Product> searchProducts(String keyword) {
        return productRepository.findByNameContainingIgnoreCase(keyword);
    }

    // FILTER PRODUCTS BY CATEGORY
    public List<Product> getProductsByCategory(Long categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new ResourceNotFoundException("Category not found");
        }

        return productRepository.findByCategoryId(categoryId);
    }

    // FILTER PRODUCTS BY PRICE RANGE
    public List<Product> getProductsByPriceRange(BigDecimal minPrice, BigDecimal maxPrice) {
        return productRepository.findByPriceBetween(minPrice, maxPrice);
    }

    // SEARCH BY NAME AND CATEGORY
    public List<Product> searchByNameAndCategory(String keyword, Long categoryId) {
        return productRepository.searchByNameAndCategory(keyword, categoryId);
    }
}
