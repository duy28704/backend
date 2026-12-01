package com.example.doan.repository;

import com.example.doan.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {

    @Modifying
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity - :qty, p.updatedAt = :now WHERE p.productId = :id AND p.stockQuantity >= :qty")
    int deductStock(@Param("id") Long id, @Param("qty") int qty, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity + :qty, p.updatedAt = :now WHERE p.productId = :id")
    int restoreStock(@Param("id") Long id, @Param("qty") int qty, @Param("now") Instant now);
}
