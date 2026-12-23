package com.mori.order;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OrderStatusTest {

    @Test
    void happyPathIsAllowed() {
        assertTrue(OrderStatus.PENDING_PAYMENT.canTransitionTo(OrderStatus.PAID));
        assertTrue(OrderStatus.PAID.canTransitionTo(OrderStatus.ACCEPTED));
        assertTrue(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.PREPARING));
        assertTrue(OrderStatus.PREPARING.canTransitionTo(OrderStatus.READY));
        assertTrue(OrderStatus.READY.canTransitionTo(OrderStatus.COMPLETED));
    }

    @Test
    void cannotSkipSteps() {
        assertFalse(OrderStatus.PENDING_PAYMENT.canTransitionTo(OrderStatus.READY));
        assertFalse(OrderStatus.PAID.canTransitionTo(OrderStatus.COMPLETED));
        assertFalse(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.READY));
    }

    @Test
    void terminalStatesAreFinal() {
        for (OrderStatus target : OrderStatus.values()) {
            assertFalse(OrderStatus.CANCELLED.canTransitionTo(target));
            assertFalse(OrderStatus.REFUNDED.canTransitionTo(target));
        }
    }

    @Test
    void cannotCancelOnceReady() {
        assertFalse(OrderStatus.READY.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.PREPARING.canTransitionTo(OrderStatus.CANCELLED));
    }
}
