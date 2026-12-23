package com.mori.payment;

import com.mori.order.OrderStatusChanged;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * When an order that was paid through a gateway is cancelled or refunded, its payment is flagged REFUND_REQUIRED
 * so finance can return the money. Card and zero-value payments are settled internally and are excluded.
 */
@Component
public class PaymentRefundListener {

    private final JdbcTemplate jdbc;

    public PaymentRefundListener(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderStatusChanged(OrderStatusChanged event) {
        switch (event.status()) {
            case CANCELLED, REFUNDED -> jdbc.update("update payments set status = 'REFUND_REQUIRED', "
                    + "failure_reason = ?, updated_at = now() where order_id = ? and status = 'SUCCESS' "
                    + "and provider not in ('membership', 'internal')",
                    "Order " + event.status() + "; return the payment through the gateway", event.orderId());
            default -> { }
        }
    }
}
