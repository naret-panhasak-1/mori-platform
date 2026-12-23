package com.mori.order;

import com.mori.common.AppException;
import com.mori.order.OrderDtos.OrderResponse;
import com.mori.outlet.OutletAccessService;
import com.mori.security.AuthUser;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pickup QR: the customer gets a code for their order; staff scan it to see whether the order can be handed over. */
@Service
public class PickupService {

    /** What the scan means for the person at the counter. */
    public enum PickupResult {
        READY_FOR_HANDOVER, NOT_READY, ALREADY_COMPLETED, NOT_COLLECTABLE
    }

    public record PickupCode(String code, String orderNumber, OrderStatus status) {
    }

    public record PickupLookup(PickupResult result, OrderResponse order) {
    }

    /** The code is only useful while the order is paid and not yet handed over. */
    private static final Set<OrderStatus> CODE_STATUSES =
            Set.of(OrderStatus.PAID, OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY);

    private final OrderRepository orders;
    private final OrderService orderService;
    private final OutletAccessService outletAccess;
    private final PickupCodeService codes;

    public PickupService(OrderRepository orders, OrderService orderService, OutletAccessService outletAccess,
                         PickupCodeService codes) {
        this.orders = orders;
        this.orderService = orderService;
        this.outletAccess = outletAccess;
        this.codes = codes;
    }

    /** The customer's QR content for one of their own pickup orders. */
    @Transactional(readOnly = true)
    public PickupCode codeFor(UUID userId, UUID orderId) {
        Order order = orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (order.getType() != OrderType.PICKUP) {
            throw AppException.conflict("PICKUP_CODE_UNAVAILABLE", "Only pickup orders have a pickup code");
        }
        if (!CODE_STATUSES.contains(order.getStatus())) {
            throw AppException.conflict("PICKUP_CODE_UNAVAILABLE",
                    "A pickup code is available once the order is paid and until it is collected");
        }
        return new PickupCode(codes.create(order.getId()), order.getOrderNumber(), order.getStatus());
    }

    /**
     * Staff scan: checks the code is genuine and that the staff member works at the order's outlet, then reports
     * whether the order can be handed over. Completing it afterwards uses the normal status change.
     */
    @Transactional(readOnly = true)
    public PickupLookup lookup(AuthUser staff, String code) {
        UUID orderId = codes.verify(code)
                .orElseThrow(() -> AppException.badRequest("INVALID_PICKUP_CODE", "This is not a valid MORI pickup code"));
        Order order = orders.findById(orderId)
                .orElseThrow(() -> AppException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (!outletAccess.canOperate(staff, order.getOutletId())) {
            throw AppException.forbidden("OUTLET_FORBIDDEN", "This order belongs to a different outlet");
        }
        PickupResult result = switch (order.getStatus()) {
            case READY -> PickupResult.READY_FOR_HANDOVER;
            case PAID, ACCEPTED, PREPARING -> PickupResult.NOT_READY;
            case COMPLETED -> PickupResult.ALREADY_COMPLETED;
            default -> PickupResult.NOT_COLLECTABLE;
        };
        return new PickupLookup(result, orderService.getAny(orderId));
    }
}
