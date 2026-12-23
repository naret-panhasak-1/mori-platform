package com.mori.common;

import com.mori.order.OrderStatusChanged;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Business counters for Prometheus/Grafana. Counted only after the order change has committed. */
@Component
public class BusinessMetrics {

    private final MeterRegistry registry;

    public BusinessMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderStatusChanged(OrderStatusChanged event) {
        registry.counter("mori.orders.status.changes", "status", event.status().name()).increment();
    }
}
