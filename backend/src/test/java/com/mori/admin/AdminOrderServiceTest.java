package com.mori.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.order.Order;
import com.mori.order.OrderRepository;
import com.mori.order.OrderService;
import com.mori.order.OrderStatus;
import com.mori.outlet.OutletRepository;
import com.mori.payment.Payment;
import com.mori.payment.PaymentRepository;
import com.mori.payment.PaymentStatus;
import com.mori.user.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AdminOrderServiceTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderService orderService = mock(OrderService.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final AdminOrderService service = new AdminOrderService(orders, orderService,
            mock(UserRepository.class), mock(OutletRepository.class), payments, audit);

    private final UUID actor = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    private Order order(OrderStatus status) {
        Order o = new Order();
        o.setId(orderId);
        o.setStatus(status);
        when(orders.findById(orderId)).thenReturn(Optional.of(o));
        return o;
    }

    @Test
    void paidRefundedAndPendingCannotBeSetDirectly() {
        for (OrderStatus target : new OrderStatus[] {OrderStatus.PAID, OrderStatus.REFUNDED, OrderStatus.PENDING_PAYMENT}) {
            AppException ex = assertThrows(AppException.class, () -> service.changeStatus(actor, orderId, target));
            assertEquals("TRANSITION_NOT_PERMITTED", ex.getCode());
        }
    }

    @Test
    void kitchenStatusIsAppliedAndAudited() {
        order(OrderStatus.PAID);

        service.changeStatus(actor, orderId, OrderStatus.ACCEPTED);

        verify(orderService).applyTransition(orderId, OrderStatus.ACCEPTED, actor);
        verify(audit).record(eq(actor), eq("ORDER_STATUS"), eq("Order"), eq(orderId), any(), any());
    }

    @Test
    void refundIsAuditedWithItsReason() {
        order(OrderStatus.COMPLETED);

        service.refund(actor, orderId, "Customer received the wrong drink");

        verify(orderService).applyTransition(orderId, OrderStatus.REFUNDED, actor);
        verify(audit).record(eq(actor), eq("ORDER_REFUND"), eq("Order"), eq(orderId), any(), any());
    }

    @Test
    void unknownOrderIsNotFound() {
        when(orders.findById(orderId)).thenReturn(Optional.empty());
        AppException ex = assertThrows(AppException.class, () -> service.refund(actor, orderId, "reason here"));
        assertEquals("ORDER_NOT_FOUND", ex.getCode());
    }

    @Test
    void onlyRefundRequiredPaymentsCanBeMarkedRefunded() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = new Payment();
        payment.setId(paymentId);
        payment.setStatus(PaymentStatus.SUCCESS);
        when(payments.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));

        AppException ex = assertThrows(AppException.class, () -> service.markRefunded(actor, paymentId));
        assertEquals("PAYMENT_NOT_AWAITING_REFUND", ex.getCode());
    }

    @Test
    void markRefundedUpdatesStatusAndAudits() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = new Payment();
        payment.setId(paymentId);
        payment.setStatus(PaymentStatus.REFUND_REQUIRED);
        when(payments.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(payments.save(any())).thenAnswer(i -> i.getArgument(0));

        var result = service.markRefunded(actor, paymentId);

        assertEquals(PaymentStatus.REFUNDED, result.status());
        verify(audit).record(eq(actor), eq("PAYMENT_MARK_REFUNDED"), eq("Payment"), eq(paymentId), any(), any());
    }
}
