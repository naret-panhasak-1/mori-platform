package com.mori.loyalty;

import com.mori.order.OrderStatusChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Runs after the order change commits, in its own transaction, so a loyalty problem can never undo a payment.
 * Both operations are idempotent, so they can be re-run safely if this ever fails.
 */
@Component
public class LoyaltyEventListener {

    private static final Logger log = LoggerFactory.getLogger(LoyaltyEventListener.class);

    private final LoyaltyService loyalty;

    public LoyaltyEventListener(LoyaltyService loyalty) {
        this.loyalty = loyalty;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderStatusChanged(OrderStatusChanged event) {
        try {
            switch (event.status()) {
                case PAID -> loyalty.earnForPaidOrder(event.orderId());
                case REFUNDED, CANCELLED -> {
                    loyalty.reverseForRefundedOrder(event.orderId());
                    loyalty.returnRedeemedPoints(event.orderId());
                }
                default -> { }
            }
        } catch (RuntimeException e) {
            log.error("Loyalty processing failed for order {} ({})", event.orderId(), event.status(), e);
        }
    }
}
