package com.mori.realtime;

import com.mori.order.OrderStatusChanged;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Pushes order status changes to STOMP subscribers only after the database transaction commits. */
@Component
public class OrderEventBroadcaster {

    private final SimpMessagingTemplate template;

    public OrderEventBroadcaster(SimpMessagingTemplate template) {
        this.template = template;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStatusChanged(OrderStatusChanged event) {
        template.convertAndSend("/topic/orders/" + event.orderId(), event);
        template.convertAndSend("/topic/outlets/" + event.outletId() + "/orders", event);
    }
}
