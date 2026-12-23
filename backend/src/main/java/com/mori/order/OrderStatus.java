package com.mori.order;

import java.util.Map;
import java.util.Set;

public enum OrderStatus {
    PENDING_PAYMENT, PAID, ACCEPTED, PREPARING, READY, COMPLETED, CANCELLED, REFUNDED;

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            PENDING_PAYMENT, Set.of(PAID, CANCELLED),
            PAID, Set.of(ACCEPTED, CANCELLED, REFUNDED),
            ACCEPTED, Set.of(PREPARING, CANCELLED, REFUNDED),
            PREPARING, Set.of(READY, REFUNDED),
            READY, Set.of(COMPLETED, REFUNDED),
            COMPLETED, Set.of(REFUNDED),
            CANCELLED, Set.of(),
            REFUNDED, Set.of());

    public boolean canTransitionTo(OrderStatus target) {
        return ALLOWED.get(this).contains(target);
    }
}
