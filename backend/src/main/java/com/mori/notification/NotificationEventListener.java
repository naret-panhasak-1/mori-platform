package com.mori.notification;

import com.mori.order.OrderStatusChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Turns order status changes into inbox messages (and pushes) once the order change has committed. */
@Component
public class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final NotificationService notifications;

    public NotificationEventListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderStatusChanged(OrderStatusChanged event) {
        String number = event.orderNumber();
        String deepLink = "mori://orders/" + event.orderId();
        try {
            switch (event.status()) {
                case PENDING_PAYMENT -> notifications.create(event.userId(), NotificationCategory.ORDER,
                        "Order received", "We received order " + number + ". Complete payment to confirm it.", deepLink);
                case PAID -> notifications.create(event.userId(), NotificationCategory.PAYMENT,
                        "Payment successful", "Order " + number + " is paid. The outlet will confirm it shortly.", deepLink);
                case ACCEPTED -> notifications.create(event.userId(), NotificationCategory.ORDER,
                        "Order accepted", "The outlet accepted order " + number + ".", deepLink);
                case PREPARING -> notifications.create(event.userId(), NotificationCategory.ORDER,
                        "Preparing your order", "Order " + number + " is being prepared.", deepLink);
                case READY -> notifications.create(event.userId(), NotificationCategory.ORDER,
                        "Your order is ready", "Order " + number + " is ready for pickup.", deepLink);
                case COMPLETED -> notifications.create(event.userId(), NotificationCategory.ORDER,
                        "Order completed", "Thanks for ordering with MORI!", deepLink);
                case CANCELLED -> notifications.create(event.userId(), NotificationCategory.ORDER,
                        "Order cancelled", "Order " + number + " was cancelled.", deepLink);
                case REFUNDED -> notifications.create(event.userId(), NotificationCategory.PAYMENT,
                        "Payment refunded", "Order " + number + " was refunded.", deepLink);
            }
        } catch (RuntimeException e) {
            log.error("Failed to create notification for order {}", event.orderId(), e);
        }
    }
}
