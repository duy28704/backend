package com.example.doan.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Table(name = "orders")
public class Order {
    @Id
    @Column(name = "order_id")
    @com.fasterxml.jackson.annotation.JsonProperty("id")
    private String orderId; // format NX-xxxxx

    @Column(name = "user_id")
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private User user;

    private String email;
    private String customerName;
    private String phone;
    
    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(columnDefinition = "TEXT")
    private String note;
    
    private String paymentMethod;
    private String transactionRef;
    private String orderDate;
    private String status;

    @Column(columnDefinition = "TEXT")
    private String itemsJson;

    private Double total;

    @Transient
    private String paymentUrl;
    
    @Builder.Default
    private Instant createdAt = Instant.now();

    private Instant updatedAt;
    private String updatedBy;
}
