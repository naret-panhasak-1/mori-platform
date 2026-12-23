package com.mori.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mori.common.AppException;
import com.mori.order.OrderDtos.OrderResponse;
import com.mori.order.PickupService.PickupResult;
import com.mori.outlet.OutletAccessService;
import com.mori.security.AuthUser;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PickupServiceTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderService orderService = mock(OrderService.class);
    private final OutletAccessService outletAccess = mock(OutletAccessService.class);
    private final PickupCodeService codes = mock(PickupCodeService.class);
    private final PickupService service = new PickupService(orders, orderService, outletAccess, codes);

    private final UUID orderId = UUID.randomUUID();
    private final UUID outletId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final AuthUser staff = new AuthUser(UUID.randomUUID(), "OUTLET_STAFF");

    private Order order(OrderStatus status, OrderType type) {
        Order o = new Order();
        o.setId(orderId);
        o.setOrderNumber("MORI-0042");
        o.setOutletId(outletId);
        o.setUserId(customerId);
        o.setType(type);
        o.setStatus(status);
        return o;
    }

    private void scanning(Order order, boolean allowed) {
        when(codes.verify("code")).thenReturn(Optional.of(orderId));
        when(orders.findById(orderId)).thenReturn(Optional.of(order));
        when(outletAccess.canOperate(staff, outletId)).thenReturn(allowed);
        when(orderService.getAny(orderId)).thenReturn(mock(OrderResponse.class));
    }

    @Test
    void aReadyOrderCanBeHandedOver() {
        scanning(order(OrderStatus.READY, OrderType.PICKUP), true);
        assertEquals(PickupResult.READY_FOR_HANDOVER, service.lookup(staff, "code").result());
    }

    @Test
    void anOrderStillBeingMadeIsNotReady() {
        for (OrderStatus status : new OrderStatus[] {OrderStatus.PAID, OrderStatus.ACCEPTED, OrderStatus.PREPARING}) {
            scanning(order(status, OrderType.PICKUP), true);
            assertEquals(PickupResult.NOT_READY, service.lookup(staff, "code").result());
        }
    }

    @Test
    void aCollectedOrderIsReportedAsAlreadyCompleted() {
        scanning(order(OrderStatus.COMPLETED, OrderType.PICKUP), true);
        assertEquals(PickupResult.ALREADY_COMPLETED, service.lookup(staff, "code").result());
    }

    @Test
    void cancelledAndRefundedOrdersCannotBeCollected() {
        for (OrderStatus status : new OrderStatus[] {OrderStatus.CANCELLED, OrderStatus.REFUNDED}) {
            scanning(order(status, OrderType.PICKUP), true);
            assertEquals(PickupResult.NOT_COLLECTABLE, service.lookup(staff, "code").result());
        }
    }

    @Test
    void staffFromAnotherOutletAreRefused() {
        scanning(order(OrderStatus.READY, OrderType.PICKUP), false);
        assertThrows(AppException.class, () -> service.lookup(staff, "code"));
    }

    @Test
    void aCodeThatIsNotGenuineIsRefused() {
        when(codes.verify("fake")).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.lookup(staff, "fake"));
    }

    @Test
    void theCustomerGetsACodeOnlyForTheirOwnPaidPickupOrder() {
        Order paid = order(OrderStatus.READY, OrderType.PICKUP);
        when(orders.findByIdAndUserId(orderId, customerId)).thenReturn(Optional.of(paid));
        when(codes.create(orderId)).thenReturn("MORI1.x.y");
        assertEquals("MORI1.x.y", service.codeFor(customerId, orderId).code());

        when(orders.findByIdAndUserId(orderId, customerId)).thenReturn(Optional.of(order(OrderStatus.PENDING_PAYMENT, OrderType.PICKUP)));
        assertThrows(AppException.class, () -> service.codeFor(customerId, orderId));
        when(orders.findByIdAndUserId(orderId, customerId)).thenReturn(Optional.of(order(OrderStatus.COMPLETED, OrderType.PICKUP)));
        assertThrows(AppException.class, () -> service.codeFor(customerId, orderId));
        when(orders.findByIdAndUserId(orderId, customerId)).thenReturn(Optional.of(order(OrderStatus.READY, OrderType.SELF_ORDER)));
        assertThrows(AppException.class, () -> service.codeFor(customerId, orderId));

        when(orders.findByIdAndUserId(any(), any())).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.codeFor(UUID.randomUUID(), orderId));
    }
}
