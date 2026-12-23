package com.mori.payment;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mori.payment.PaymentProvider.WebhookEvent;
import com.mori.payment.PaymentProvider.WebhookStatus;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class BakongPaymentPollerTest {

    private static final Instant NOW = Instant.parse("2026-10-12T03:00:00Z");

    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final BakongClient client = mock(BakongClient.class);
    private final PaymentService service = mock(PaymentService.class);
    private final BakongProperties props = new BakongProperties("https://x", "t", "mori@bank", "MERCHANT", "1", "Bank",
            "MORI", "Phnom Penh", 10, 5000);
    private final BakongPaymentPoller poller = new BakongPaymentPoller(payments, client, service, props);

    private Payment payment(PaymentStatus status, Instant createdAt) {
        Payment p = new Payment();
        p.setProvider("bakong");
        p.setProviderRef("md5abc");
        p.setStatus(status);
        p.setAmount(new BigDecimal("4.50"));
        p.setCurrency("USD");
        p.setCreatedAt(createdAt);
        return p;
    }

    private void waiting(Payment... list) {
        when(payments.findByProviderAndStatusInAndCreatedAtAfter(eq("bakong"), any(), any())).thenReturn(List.of(list));
    }

    @Test
    void aConfirmedTransactionSettlesThePayment() throws Exception {
        waiting(payment(PaymentStatus.PENDING, NOW.minus(Duration.ofMinutes(1))));
        when(client.checkByMd5("md5abc")).thenReturn(Optional.of(
                new BakongClient.Transaction("h", "payer@bank", "mori@bank", "USD", new BigDecimal("4.50"), "{raw}")));

        poller.processPending(NOW);

        ArgumentCaptor<WebhookEvent> event = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(service).handleProviderEvent(eq("bakong"), eq("{raw}"), event.capture());
        org.junit.jupiter.api.Assertions.assertEquals(WebhookStatus.SUCCESS, event.getValue().status());
        org.junit.jupiter.api.Assertions.assertEquals(0, new BigDecimal("4.50").compareTo(event.getValue().amount()));
        org.junit.jupiter.api.Assertions.assertEquals("md5abc", event.getValue().providerRef());
    }

    @Test
    void aUnpaidQrWithinItsLifetimeIsLeftAlone() throws Exception {
        waiting(payment(PaymentStatus.PENDING, NOW.minus(Duration.ofMinutes(3))));
        when(client.checkByMd5("md5abc")).thenReturn(Optional.empty());

        poller.processPending(NOW);

        verify(service, never()).handleProviderEvent(anyString(), anyString(), any());
    }

    @Test
    void anExpiredUnpaidQrBecomesAFailedPayment() throws Exception {
        waiting(payment(PaymentStatus.PENDING, NOW.minus(Duration.ofMinutes(11))));
        when(client.checkByMd5("md5abc")).thenReturn(Optional.empty());

        poller.processPending(NOW);

        ArgumentCaptor<WebhookEvent> event = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(service).handleProviderEvent(eq("bakong"), anyString(), event.capture());
        org.junit.jupiter.api.Assertions.assertEquals(WebhookStatus.FAILED, event.getValue().status());
    }

    @Test
    void aCancelledPaymentIsNeverMarkedFailedButStillCheckedForMoney() throws Exception {
        waiting(payment(PaymentStatus.CANCELLED, NOW.minus(Duration.ofMinutes(11))));
        when(client.checkByMd5("md5abc")).thenReturn(Optional.empty());

        poller.processPending(NOW);

        verify(service, never()).handleProviderEvent(anyString(), anyString(), any());
    }

    @Test
    void aBakongOutageDoesNotStopTheOtherPayments() throws Exception {
        Payment first = payment(PaymentStatus.PENDING, NOW.minus(Duration.ofMinutes(1)));
        first.setProviderRef("first");
        Payment second = payment(PaymentStatus.PENDING, NOW.minus(Duration.ofMinutes(1)));
        second.setProviderRef("second");
        waiting(first, second);
        when(client.checkByMd5("first")).thenThrow(new IOException("down"));
        when(client.checkByMd5("second")).thenReturn(Optional.of(
                new BakongClient.Transaction("h", null, "mori@bank", "USD", new BigDecimal("4.50"), "{raw}")));

        poller.processPending(NOW);

        verify(service).handleProviderEvent(eq("bakong"), eq("{raw}"), any());
    }

    @Test
    void aTransactionInTheWrongCurrencyFailsInsteadOfPaying() throws Exception {
        waiting(payment(PaymentStatus.PENDING, NOW.minus(Duration.ofMinutes(1))));
        when(client.checkByMd5("md5abc")).thenReturn(Optional.of(
                new BakongClient.Transaction("h", null, "mori@bank", "KHR", new BigDecimal("4.50"), "{raw}")));

        poller.processPending(NOW);

        ArgumentCaptor<WebhookEvent> event = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(service).handleProviderEvent(eq("bakong"), anyString(), event.capture());
        org.junit.jupiter.api.Assertions.assertEquals(WebhookStatus.FAILED, event.getValue().status());
    }
}
