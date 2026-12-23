package com.mori.admin;

import com.mori.admin.AdminDtos.AdminOrderDetail;
import com.mori.admin.AdminDtos.AdminOrderRow;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.order.Order;
import com.mori.order.OrderDtos.OrderResponse;
import com.mori.order.OrderRepository;
import com.mori.order.OrderService;
import com.mori.order.OrderStatus;
import com.mori.order.OrderType;
import com.mori.outlet.Outlet;
import com.mori.outlet.OutletRepository;
import com.mori.payment.Payment;
import com.mori.payment.PaymentDtos.PaymentResponse;
import com.mori.payment.PaymentRepository;
import com.mori.payment.PaymentStatus;
import com.mori.user.User;
import com.mori.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminOrderService {

    /** Statuses an admin may set directly. PAID comes from payment, REFUNDED from the refund action. */
    static final Set<OrderStatus> STATUS_TARGETS = Set.of(OrderStatus.ACCEPTED, OrderStatus.PREPARING,
            OrderStatus.READY, OrderStatus.COMPLETED, OrderStatus.CANCELLED);

    private final OrderRepository orders;
    private final OrderService orderService;
    private final UserRepository users;
    private final OutletRepository outlets;
    private final PaymentRepository payments;
    private final AuditService audit;

    public AdminOrderService(OrderRepository orders, OrderService orderService, UserRepository users,
                             OutletRepository outlets, PaymentRepository payments, AuditService audit) {
        this.orders = orders;
        this.orderService = orderService;
        this.users = users;
        this.outlets = outlets;
        this.payments = payments;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminOrderRow> search(OrderStatus status, UUID outletId, OrderType type, UUID userId,
                                              String q, Instant from, Instant to, int page, int size) {
        Specification<Order> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (outletId != null) {
                ps.add(cb.equal(root.get("outletId"), outletId));
            }
            if (type != null) {
                ps.add(cb.equal(root.get("type"), type));
            }
            if (userId != null) {
                ps.add(cb.equal(root.get("userId"), userId));
            }
            if (q != null && !q.isBlank()) {
                ps.add(cb.like(cb.lower(root.get("orderNumber")), "%" + q.trim().toLowerCase() + "%"));
            }
            if (from != null) {
                ps.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                ps.add(cb.lessThan(root.get("createdAt"), to));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Order> result = orders.findAll(spec, PageRequest.of(Math.max(page, 0),
                Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "createdAt")));
        Map<UUID, User> customers = users.findAllById(
                result.getContent().stream().map(Order::getUserId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<UUID, Outlet> outletMap = outlets.findAllById(
                result.getContent().stream().map(Order::getOutletId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Outlet::getId, Function.identity()));
        return PageResponse.of(result, o -> {
            User customer = customers.get(o.getUserId());
            Outlet outlet = outletMap.get(o.getOutletId());
            return new AdminOrderRow(o.getId(), o.getOrderNumber(), o.getUserId(),
                    customer == null ? null : customer.getFullName(), customer == null ? null : customer.getPhone(),
                    o.getOutletId(), outlet == null ? null : outlet.getName(), o.getType(), o.getStatus(),
                    o.getTotal(), o.getCurrency(), o.getCreatedAt(), o.getPaidAt());
        });
    }

    @Transactional(readOnly = true)
    public AdminOrderDetail detail(UUID orderId) {
        OrderResponse response = orderService.getAny(orderId);
        Order order = orders.findById(orderId).orElseThrow();
        User customer = users.findById(order.getUserId()).orElse(null);
        List<PaymentResponse> paymentList = payments.findByOrderIdOrderByCreatedAtDesc(orderId).stream()
                .map(PaymentResponse::from).toList();
        return new AdminOrderDetail(response, customer == null ? null : customer.getFullName(),
                customer == null ? null : customer.getPhone(), paymentList);
    }

    @Transactional
    public OrderResponse changeStatus(UUID actor, UUID orderId, OrderStatus target) {
        if (!STATUS_TARGETS.contains(target)) {
            throw AppException.forbidden("TRANSITION_NOT_PERMITTED",
                    "Status " + target + " cannot be set here. Payment sets PAID; use the refund action for REFUNDED.");
        }
        OrderStatus before = orders.findById(orderId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found")).getStatus();
        OrderResponse result = orderService.applyTransition(orderId, target, actor);
        audit.record(actor, "ORDER_STATUS", "Order", orderId, Map.of("status", before), Map.of("status", target));
        return result;
    }

    /**
     * Refunds an order. Card payments go back to the card automatically; gateway payments are flagged
     * REFUND_REQUIRED so the money can be returned through the gateway and then confirmed with markRefunded().
     */
    @Transactional
    public OrderResponse refund(UUID actor, UUID orderId, String reason) {
        OrderStatus before = orders.findById(orderId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found")).getStatus();
        OrderResponse result = orderService.applyTransition(orderId, OrderStatus.REFUNDED, actor);
        audit.record(actor, "ORDER_REFUND", "Order", orderId, Map.of("status", before),
                Map.of("status", OrderStatus.REFUNDED, "reason", reason));
        return result;
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> searchPayments(PaymentStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Payment> result = status == null ? payments.findAll(pageable) : payments.findByStatus(status, pageable);
        return PageResponse.of(result, PaymentResponse::from);
    }

    /** Confirms that a REFUND_REQUIRED gateway payment has been returned to the customer. */
    @Transactional
    public PaymentResponse markRefunded(UUID actor, UUID paymentId) {
        Payment payment = payments.findByIdForUpdate(paymentId)
                .orElseThrow(() -> AppException.notFound("PAYMENT_NOT_FOUND", "Payment not found"));
        if (payment.getStatus() != PaymentStatus.REFUND_REQUIRED) {
            throw AppException.conflict("PAYMENT_NOT_AWAITING_REFUND", "This payment is not awaiting a refund");
        }
        payment.setStatus(PaymentStatus.REFUNDED);
        payment = payments.save(payment);
        audit.record(actor, "PAYMENT_MARK_REFUNDED", "Payment", paymentId,
                Map.of("status", PaymentStatus.REFUND_REQUIRED), Map.of("status", PaymentStatus.REFUNDED));
        return PaymentResponse.from(payment);
    }
}
