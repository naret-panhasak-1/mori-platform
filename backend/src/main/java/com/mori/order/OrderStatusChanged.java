package com.mori.order;

import java.time.Instant;
import java.util.UUID;

/** Published inside the transaction that changes an order's status; broadcast after commit. */
public record OrderStatusChanged(UUID orderId, UUID userId, UUID outletId, String orderNumber,
                                 OrderStatus status, Instant at) {
}
