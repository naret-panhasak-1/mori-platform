package com.mori.payment;

import com.mori.common.AppException;
import com.mori.config.AppProperties;
import com.mori.membership.CardTransaction;
import com.mori.membership.MembershipService;
import com.mori.order.Order;
import com.mori.order.OrderRepository;
import com.mori.order.OrderService;
import com.mori.order.OrderStatus;
import com.mori.payment.PaymentDtos.PaymentResponse;
import com.mori.payment.PaymentProvider.WebhookEvent;
import com.mori.payment.PaymentProvider.WebhookStatus;
import com.mori.security.HashUtil;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final OrderRepository orders;
    private final OrderService orderService;
    private final MembershipService membership;
    private final JdbcTemplate jdbc;
    private final Map<String, PaymentProvider> providers = new HashMap<>();
    private final PaymentProvider activeProvider;

    public PaymentService(PaymentRepository payments, OrderRepository orders, OrderService orderService,
                          MembershipService membership, JdbcTemplate jdbc, List<PaymentProvider> providerBeans, AppProperties props) {
        this.payments = payments;
        this.orders = orders;
        this.orderService = orderService;
        this.membership = membership;
        this.jdbc = jdbc;
        providerBeans.forEach(p -> providers.put(p.name(), p));
        this.activeProvider = providers.get(props.payment().provider());
        if (activeProvider == null) {
            throw new IllegalStateException("No payment provider registered with name '"
                    + props.payment().provider() + "'. Available: " + providers.keySet());
        }
    }

    /** Creates a payment attempt for an order. Idempotent per (user, Idempotency-Key). */
    @Transactional
    public PaymentResponse initiate(UUID userId, UUID orderId, PaymentMethod method, UUID cardId,
                                    String idempotencyKey) {
        String key = HashUtil.sha256Hex(userId + ":" + idempotencyKey);
        var existing = payments.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            if (!existing.get().getOrderId().equals(orderId)) {
                throw AppException.conflict("IDEMPOTENCY_KEY_REUSED", "This Idempotency-Key was used for another order");
            }
            return PaymentResponse.from(existing.get());
        }
        Order order = orders.findByIdForUpdate(orderId)
                .filter(o -> o.getUserId().equals(userId))
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw AppException.conflict("ORDER_NOT_PAYABLE", "This order is no longer awaiting payment");
        }

        // Fully discounted order: nothing to charge.
        if (order.getTotal().signum() == 0) {
            Payment free = newPayment(order, method, key, "internal");
            free.setStatus(PaymentStatus.SUCCESS);
            free = payments.saveAndFlush(free);
            orderService.applyTransition(order.getId(), OrderStatus.PAID, userId);
            return PaymentResponse.from(free);
        }

        payments.findByOrderIdAndStatus(orderId, PaymentStatus.PENDING).forEach(previous -> {
            previous.setStatus(PaymentStatus.CANCELLED);
            payments.save(previous);
        });
        if (method == PaymentMethod.MEMBERSHIP_CARD) {
            return payWithCard(userId, order, key, cardId);
        }
        Payment payment = payments.saveAndFlush(newPayment(order, method, key, activeProvider.name()));
        PaymentProvider.Initiation initiation = activeProvider.initiate(payment, order);
        payment.setProviderRef(initiation.providerRef());
        payment.setQrPayload(initiation.qrPayload());
        return PaymentResponse.from(payments.save(payment));
    }

    /** Card payments are settled instantly and atomically: debit the card, mark paid, move the order to PAID. */
    private PaymentResponse payWithCard(UUID userId, Order order, String key, UUID cardId) {
        Payment payment = payments.saveAndFlush(newPayment(order, PaymentMethod.MEMBERSHIP_CARD, key, "membership"));
        CardTransaction charge = membership.debitForOrder(userId, cardId, order.getId(), order.getTotal());
        payment.setProviderRef(charge.getId().toString());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment = payments.saveAndFlush(payment);
        orderService.applyTransition(order.getId(), OrderStatus.PAID, userId);
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID userId, UUID paymentId) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> AppException.notFound("PAYMENT_NOT_FOUND", "Payment not found"));
        orders.findByIdAndUserId(payment.getOrderId(), userId)
                .orElseThrow(() -> AppException.notFound("PAYMENT_NOT_FOUND", "Payment not found"));
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> listForOrder(UUID userId, UUID orderId) {
        orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        return payments.findByOrderIdOrderByCreatedAtDesc(orderId).stream().map(PaymentResponse::from).toList();
    }

    /**
     * Processes a gateway callback: verifies the signature, ignores duplicates, checks the amount and only then
     * marks the payment and order as paid. Lock order is always order -> payment (same as initiate()).
     */
    @Transactional
    public void handleWebhook(String providerName, String rawBody, Map<String, String> headers) {
        PaymentProvider provider = providers.get(providerName);
        if (provider == null) {
            throw AppException.notFound("UNKNOWN_PROVIDER", "Unknown payment provider");
        }
        Map<String, String> ci = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        ci.putAll(headers);
        WebhookEvent event = provider.parseWebhook(rawBody, ci);
        handleProviderEvent(providerName, rawBody, event);
    }

    /**
     * Applies an already-authenticated provider event (a verified webhook, or a payment the provider confirmed when we
     * asked it). Duplicate events are ignored; the amount is checked before an order is marked paid.
     */
    @Transactional
    public void handleProviderEvent(String providerName, String rawBody, WebhookEvent event) {
        int inserted = jdbc.update("insert into payment_webhook_events (provider, event_id, payload) "
                + "values (?, ?, to_jsonb(?::text)) on conflict (provider, event_id) do nothing",
                providerName, event.eventId(), rawBody);
        if (inserted == 0) {
            return;
        }
        Payment found = payments.findByProviderAndProviderRef(providerName, event.providerRef()).orElse(null);
        if (found == null) {
            log.warn("Webhook {} references unknown payment {}", event.eventId(), event.providerRef());
            markProcessed(providerName, event.eventId());
            return;
        }
        Order order = orders.findByIdForUpdate(found.getOrderId()).orElseThrow();
        Payment payment = payments.findByIdForUpdate(found.getId()).orElseThrow();
        apply(event, payment, order);
        markProcessed(providerName, event.eventId());
    }

    private void apply(WebhookEvent event, Payment payment, Order order) {
        PaymentStatus current = payment.getStatus();
        boolean settled = current == PaymentStatus.SUCCESS || current == PaymentStatus.REFUNDED
                || current == PaymentStatus.REFUND_REQUIRED;
        if (settled) {
            return;
        }
        if (event.status() == WebhookStatus.FAILED) {
            if (current == PaymentStatus.PENDING) {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailureReason(truncate(event.failureReason(), 500));
                payments.save(payment);
            }
            return;
        }
        if (event.amount() != null && event.amount().compareTo(payment.getAmount()) != 0) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Amount mismatch: expected " + payment.getAmount() + " received " + event.amount());
            payments.save(payment);
            log.error("Payment {} amount mismatch: expected {} received {}", payment.getId(),
                    payment.getAmount(), event.amount());
            return;
        }
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            payment.setStatus(PaymentStatus.SUCCESS);
            payments.saveAndFlush(payment);
            orderService.applyTransition(order.getId(), OrderStatus.PAID, null);
        } else {
            payment.setStatus(PaymentStatus.REFUND_REQUIRED);
            payment.setFailureReason("Order was " + order.getStatus() + " when payment arrived; refund required");
            payments.save(payment);
            log.warn("Payment {} arrived for order {} in status {}; refund required", payment.getId(),
                    order.getId(), order.getStatus());
        }
    }

    private void markProcessed(String provider, String eventId) {
        jdbc.update("update payment_webhook_events set processed = true where provider = ? and event_id = ?",
                provider, eventId);
    }

    private static Payment newPayment(Order order, PaymentMethod method, String key, String provider) {
        Payment payment = new Payment();
        payment.setOrderId(order.getId());
        payment.setProvider(provider);
        payment.setMethod(method);
        payment.setAmount(order.getTotal());
        payment.setCurrency(order.getCurrency());
        payment.setIdempotencyKey(key);
        return payment;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
