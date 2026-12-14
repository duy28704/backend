package com.example.doan.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

@Entity
@Table(name = "products")
@DynamicUpdate
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "product_id")
    @com.fasterxml.jackson.annotation.JsonProperty("id")
    private Long productId;

    @Column(nullable = false, length = 1000)
    private String name;

    private Double price;

    @Column(length = 1500, unique = true)
    private String link;

    @Column(columnDefinition = "TEXT")
    private String images;

    @Column(name = "brand_id")
    private Long brandId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "brand_id", insertable = false, updatable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Brand brandEntity;

    @Column(name = "category_id")
    private Long categoryId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "category_id", insertable = false, updatable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Category categoryEntity;

    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty("brand")
    public String getBrand() {
        return brandEntity != null ? brandEntity.getName() : null;
    }

    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty("category")
    public String getCategory() {
        return categoryEntity != null ? categoryEntity.getName() : null;
    }

    @Column(columnDefinition = "TEXT")
    private String shortDescription;

    @Column(length = 255)
    private String tag;

    @Column(columnDefinition = "TEXT")
    private String specsJson;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "stock_quantity", nullable = false)
    private Integer stockQuantity = 0;

    @Column(name = "low_stock_threshold", nullable = false)
    private Integer lowStockThreshold = 0;

    @Column(nullable = false)
    private boolean deleted = false;

    private Instant deletedAt;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
}