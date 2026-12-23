package com.mori.order;

import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cancels orders that were never paid so their promotion usage and the kitchen queue are not held forever. */
@Component
public class OrderExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(OrderExpiryJob.class);
    private static final Duration MAX_UNPAID_AGE = Duration.ofMinutes(30);

    private final OrderRepository orders;
    private final OrderService orderService;

    public OrderExpiryJob(OrderRepository orders, OrderService orderService) {
        this.orders = orders;
        this.orderService = orderService;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void cancelAbandonedOrders() {
        Instant cutoff = Instant.now().minus(MAX_UNPAID_AGE);
        for (Order order : orders.findByStatusAndCreatedAtBefore(OrderStatus.PENDING_PAYMENT, cutoff)) {
            try {
                orderService.expireIfUnpaid(order.getId());
            } catch (RuntimeException e) {
                log.warn("Could not expire order {}: {}", order.getId(), e.getMessage());
            }
        }
    }
}
