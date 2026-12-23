package com.mori.order;

import com.mori.common.AppException;
import com.mori.order.OrderDtos.CreateOrderRequest;
import com.mori.order.OrderDtos.OrderItemDto;
import com.mori.order.OrderDtos.OrderResponse;
import com.mori.order.OrderDtos.OrderSummary;
import com.mori.order.OrderDtos.Quote;
import com.mori.order.OrderDtos.QuotedItem;
import com.mori.order.OrderDtos.TimelineEntry;
import com.mori.coupon.CouponService;
import com.mori.loyalty.LoyaltyService;
import com.mori.outlet.Outlet;
import com.mori.outlet.OutletAccessService;
import com.mori.outlet.OutletRepository;
import com.mori.outlet.OutletTable;
import com.mori.outlet.OutletTableRepository;
import com.mori.promotion.PromotionService;
import com.mori.reward.RewardService;
import com.mori.security.AuthUser;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderService {

    /** Statuses a kitchen/outlet user may move an order into. Payment and refunds are not staff actions. */
    private static final Set<OrderStatus> STAFF_TARGETS =
            Set.of(OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.COMPLETED,
                    OrderStatus.CANCELLED);

    private static final List<OrderStatus> ACTIVE_KITCHEN_STATUSES =
            List.of(OrderStatus.PAID, OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY);

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OrderStatusHistoryRepository history;
    private final OutletRepository outlets;
    private final OutletTableRepository tables;
    private final PricingService pricing;
    private final OutletAccessService access;
    private final PromotionService promotions;
    private final RewardService rewards;
    private final CouponService coupons;
    private final LoyaltyService loyalty;
    private final ApplicationEventPublisher events;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public OrderService(OrderRepository orders, OrderItemRepository items, OrderStatusHistoryRepository history,
                        OutletRepository outlets, OutletTableRepository tables, PricingService pricing,
                        OutletAccessService access, PromotionService promotions, RewardService rewards,
                        CouponService coupons, LoyaltyService loyalty, ApplicationEventPublisher events,
                        JdbcTemplate jdbc,
                        PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.items = items;
        this.history = history;
        this.outlets = outlets;
        this.tables = tables;
        this.pricing = pricing;
        this.access = access;
        this.promotions = promotions;
        this.rewards = rewards;
        this.coupons = coupons;
        this.loyalty = loyalty;
        this.events = events;
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** Idempotent: repeating a request with the same key returns the order created the first time. */
    public OrderResponse create(UUID userId, String idempotencyKey, CreateOrderRequest req) {
        try {
            return tx.execute(status -> doCreate(userId, idempotencyKey, req));
        } catch (DataIntegrityViolationException e) {
            return orders.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                    .map(this::toResponse)
                    .orElseThrow(() -> e);
        }
    }

    private OrderResponse doCreate(UUID userId, String idempotencyKey, CreateOrderRequest req) {
        var existing = orders.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }
        Outlet outlet = pricing.requireOrderableOutlet(req.outletId(), req.type());
        UUID tableId = null;
        Instant pickupTime = null;
        if (req.type() == OrderType.PICKUP) {
            pickupTime = validatePickupTime(req.pickupTime(), outlet);
        } else {
            tableId = resolveTable(req.tableToken(), outlet).getId();
        }
        Quote quote = pricing.price(outlet, req.type(), req.items(), userId, req.promotionId(), req.userRewardId(),
                req.userCouponId(), req.pointsToRedeem());

        Long sequence = jdbc.queryForObject("select nextval('order_number_seq')", Long.class);
        Order order = new Order();
        order.setOrderNumber("M" + sequence);
        order.setUserId(userId);
        order.setOutletId(outlet.getId());
        order.setType(req.type());
        order.setTableId(tableId);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setPickupTime(pickupTime);
        order.setSubtotal(quote.subtotal());
        order.setDiscountTotal(quote.discountTotal());
        order.setPointsDiscount(quote.pointsDiscount());
        order.setTotal(quote.total());
        order.setCurrency(quote.currency());
        order.setNote(req.note() == null || req.note().isBlank() ? null : req.note().trim());
        order.setPromotionId(quote.promotionId());
        order.setUserRewardId(quote.userRewardId());
        order.setUserCouponId(quote.userCouponId());
        order.setPointsRedeemed(quote.pointsRedeemed());
        order.setIdempotencyKey(idempotencyKey);
        order = orders.saveAndFlush(order);
        if (quote.promotionId() != null) {
            promotions.reserve(quote.promotionId(), userId, order.getId());
        }
        if (quote.userRewardId() != null) {
            rewards.reserve(quote.userRewardId(), userId, order.getId());
        }
        if (quote.userCouponId() != null) {
            coupons.reserve(quote.userCouponId(), userId, order.getId());
        }
        if (quote.pointsRedeemed() > 0) {
            loyalty.redeemPointsForOrder(userId, order.getId(), quote.pointsRedeemed(), order.getOrderNumber());
        }

        List<OrderItem> lines = new ArrayList<>();
        for (QuotedItem q : quote.items()) {
            OrderItem line = new OrderItem();
            line.setOrderId(order.getId());
            line.setProductId(q.productId());
            line.setProductName(q.productName());
            line.setQuantity(q.quantity());
            line.setUnitPrice(q.unitPrice());
            line.setLineTotal(q.lineTotal());
            line.setNote(q.note());
            List<Map<String, Object>> optionSnapshot = new ArrayList<>();
            q.options().forEach(o -> {
                Map<String, Object> snapshot = new LinkedHashMap<>();
                snapshot.put("id", o.id().toString());
                snapshot.put("group", o.group());
                snapshot.put("groupType", o.groupType());
                snapshot.put("name", o.name());
                snapshot.put("priceDelta", o.priceDelta());
                optionSnapshot.add(snapshot);
            });
            line.setOptions(optionSnapshot);
            lines.add(line);
        }
        items.saveAll(lines);
        recordStatus(order, userId);
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public Quote quote(UUID userId, UUID outletId, OrderType type, List<OrderDtos.OrderItemRequest> lines,
                       UUID promotionId, UUID userRewardId, UUID userCouponId, int pointsToRedeem) {
        return pricing.quote(userId, outletId, type, lines, promotionId, userRewardId, userCouponId,
                pointsToRedeem);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(UUID userId, UUID orderId) {
        Order order = orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        return toResponse(order);
    }

    /** Back-office read: any order, without the ownership check. */
    @Transactional(readOnly = true)
    public OrderResponse getAny(UUID orderId) {
        return toResponse(orders.findById(orderId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found")));
    }

    @Transactional(readOnly = true)
    public List<OrderSummary> list(UUID userId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        return orders.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(Math.max(page, 0), safeSize))
                .stream().map(OrderSummary::from).toList();
    }

    @Transactional
    public OrderResponse cancelByCustomer(UUID userId, UUID orderId) {
        // Lock first so a payment webhook arriving at the same moment cannot be overtaken by the cancel.
        Order order = orders.findByIdForUpdate(orderId)
                .filter(o -> o.getUserId().equals(userId))
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw AppException.conflict("ORDER_NOT_CANCELLABLE",
                    "Only orders awaiting payment can be cancelled by the customer");
        }
        return applyTransition(orderId, OrderStatus.CANCELLED, userId);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> kitchenOrders(AuthUser actor, UUID outletId, List<OrderStatus> statuses) {
        requireOutletAccess(actor, outletId);
        List<OrderStatus> filter = statuses == null || statuses.isEmpty() ? ACTIVE_KITCHEN_STATUSES : statuses;
        return orders.findByOutletIdAndStatusInOrderByCreatedAtAsc(outletId, filter).stream()
                .map(this::toResponse).toList();
    }

    @Transactional
    public OrderResponse staffTransition(AuthUser actor, UUID orderId, OrderStatus target) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        requireOutletAccess(actor, order.getOutletId());
        if (!STAFF_TARGETS.contains(target)) {
            throw AppException.forbidden("TRANSITION_NOT_PERMITTED", "You cannot set an order to " + target);
        }
        return applyTransition(orderId, target, actor.id());
    }

    /**
     * Moves an order to a new status: locks the row, validates the state machine, writes history and
     * publishes an event that is broadcast to WebSocket subscribers after commit. Also used by the
     * payment flow to mark orders PAID.
     */
    @Transactional
    public OrderResponse applyTransition(UUID orderId, OrderStatus target, UUID actorUserId) {
        Order order = orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (order.getStatus() == target) {
            return toResponse(order);
        }
        if (!order.getStatus().canTransitionTo(target)) {
            throw AppException.conflict("INVALID_STATUS_TRANSITION",
                    "Cannot change order from " + order.getStatus() + " to " + target);
        }
        order.setStatus(target);
        if (target == OrderStatus.PAID) {
            order.setPaidAt(Instant.now());
        }
        order = orders.save(order);
        if (target == OrderStatus.CANCELLED) {
            promotions.release(order.getId());
            rewards.release(order.getId());
            coupons.release(order.getId());
        }
        recordStatus(order, actorUserId);
        return toResponse(order);
    }

    /** Cancels an order only if it is still unpaid at the moment the row is locked (used by the expiry job). */
    @Transactional
    public void expireIfUnpaid(UUID orderId) {
        Order order = orders.findByIdForUpdate(orderId).orElse(null);
        if (order != null && order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            applyTransition(orderId, OrderStatus.CANCELLED, null);
        }
    }

    private void recordStatus(Order order, UUID actorUserId) {
        OrderStatusHistory entry = new OrderStatusHistory();
        entry.setOrderId(order.getId());
        entry.setStatus(order.getStatus());
        entry.setActorUserId(actorUserId);
        history.save(entry);
        events.publishEvent(new OrderStatusChanged(order.getId(), order.getUserId(), order.getOutletId(),
                order.getOrderNumber(), order.getStatus(), Instant.now()));
    }

    private void requireOutletAccess(AuthUser actor, UUID outletId) {
        if (!access.canOperate(actor, outletId)) {
            throw AppException.forbidden("OUTLET_ACCESS_DENIED", "You do not have access to this outlet");
        }
    }

    private Instant validatePickupTime(Instant requested, Outlet outlet) {
        if (requested == null) {
            throw AppException.badRequest("PICKUP_TIME_REQUIRED", "Select a pickup time");
        }
        Instant now = Instant.now();
        Instant earliest = now.plus(Duration.ofMinutes(outlet.getPrepMinutes())).minus(Duration.ofMinutes(1));
        if (requested.isBefore(earliest)) {
            throw AppException.badRequest("PICKUP_TIME_TOO_SOON",
                    "Pickup time must be at least " + outlet.getPrepMinutes() + " minutes from now");
        }
        if (requested.isAfter(now.plus(Duration.ofHours(24)))) {
            throw AppException.badRequest("PICKUP_TIME_TOO_FAR", "Pickup time must be within the next 24 hours");
        }
        return requested;
    }

    private OutletTable resolveTable(String tableToken, Outlet outlet) {
        if (tableToken == null || tableToken.isBlank()) {
            throw AppException.badRequest("TABLE_REQUIRED", "Scan the table QR code to place a self order");
        }
        return tables.findByQrToken(tableToken)
                .filter(t -> t.isActive() && t.getOutletId().equals(outlet.getId()))
                .orElseThrow(() -> AppException.badRequest("INVALID_TABLE", "This QR code does not belong to the outlet"));
    }

    private OrderResponse toResponse(Order o) {
        String outletName = outlets.findById(o.getOutletId()).map(Outlet::getName).orElse(null);
        List<OrderItemDto> lines = items.findByOrderId(o.getId()).stream()
                .map(i -> new OrderItemDto(i.getProductId(), i.getProductName(), i.getQuantity(),
                        i.getUnitPrice(), i.getLineTotal(), i.getOptions(), i.getNote()))
                .toList();
        List<TimelineEntry> timeline = history.findByOrderIdOrderByCreatedAtAsc(o.getId()).stream()
                .map(h -> new TimelineEntry(h.getStatus(), h.getCreatedAt()))
                .toList();
        return new OrderResponse(o.getId(), o.getOrderNumber(), o.getOutletId(), outletName, o.getType(),
                o.getStatus(), o.getTableId(), o.getPickupTime(), lines, o.getSubtotal(), o.getDiscountTotal(),
                o.getPointsDiscount(), o.getTotal(), o.getCurrency(), o.getNote(), o.getCreatedAt(),
                o.getPaidAt(), timeline);
    }
}
