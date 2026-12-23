package com.mori.order;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "orders")
@Getter
@Setter
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String orderNumber;
    private UUID userId;
    private UUID outletId;

    @Enumerated(EnumType.STRING)
    private OrderType type;

    private UUID tableId;

    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.PENDING_PAYMENT;

    private Instant pickupTime;
    private BigDecimal subtotal;
    private BigDecimal discountTotal = BigDecimal.ZERO;
    private BigDecimal pointsDiscount = BigDecimal.ZERO;
    private BigDecimal total;
    private String currency = "USD";
    private UUID promotionId;
    private UUID userRewardId;
    private UUID userCouponId;
    private int pointsRedeemed;
    private String note;
    private String idempotencyKey;
    private Instant paidAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
