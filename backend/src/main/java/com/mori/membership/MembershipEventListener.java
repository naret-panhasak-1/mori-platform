package com.mori.membership;

import com.mori.order.OrderStatusChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Returns card payments to the card once an order is cancelled or refunded. Idempotent. */
@Component
public class MembershipEventListener {

    private static final Logger log = LoggerFactory.getLogger(MembershipEventListener.class);

    private final MembershipService membership;

    public MembershipEventListener(MembershipService membership) {
        this.membership = membership;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderStatusChanged(OrderStatusChanged event) {
        switch (event.status()) {
            case CANCELLED, REFUNDED -> {
                try {
                    membership.refundOrderPayment(event.orderId(), event.userId());
                } catch (RuntimeException e) {
                    log.error("Card refund failed for order {}", event.orderId(), e);
                }
            }
            default -> { }
        }
    }
}
