package com.mori.payment;

import com.mori.payment.PaymentProvider.WebhookEvent;
import com.mori.payment.PaymentProvider.WebhookStatus;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Settles Bakong payments. Every few seconds it asks Bakong about each payment still waiting (or cancelled a moment
 * ago, in case the customer paid anyway). A confirmed transaction goes through {@link PaymentService}, which checks
 * the amount, ignores duplicates and refuses to mark an already-closed order as paid. A QR that nobody paid before
 * it expired is marked FAILED so the app can offer a retry.
 */
@Component
@ConditionalOnProperty(name = "mori.payment.provider", havingValue = "bakong")
public class BakongPaymentPoller {

    private static final Logger log = LoggerFactory.getLogger(BakongPaymentPoller.class);
    /** Extra time after expiry in which a payment is still checked, to cover clock differences. */
    private static final Duration GRACE = Duration.ofMinutes(2);

    private final PaymentRepository payments;
    private final BakongClient client;
    private final PaymentService paymentService;
    private final BakongProperties props;

    public BakongPaymentPoller(PaymentRepository payments, BakongClient client, PaymentService paymentService,
                               BakongProperties props) {
        this.payments = payments;
        this.client = client;
        this.paymentService = paymentService;
        this.props = props;
    }

    @Scheduled(fixedDelayString = "${mori.payment.bakong.poll-interval-ms:5000}", initialDelay = 10_000)
    public void poll() {
        processPending(Instant.now());
    }

    void processPending(Instant now) {
        Duration ttl = Duration.ofMinutes(props.qrTtlMinutes());
        List<Payment> waiting = payments.findByProviderAndStatusInAndCreatedAtAfter(BakongPaymentProvider.NAME,
                List.of(PaymentStatus.PENDING, PaymentStatus.CANCELLED), now.minus(ttl).minus(GRACE));
        for (Payment payment : waiting) {
            try {
                check(payment, now, ttl);
            } catch (IOException e) {
                log.warn("Bakong check failed for payment {}: {}", payment.getId(), e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                log.error("Could not settle Bakong payment {}", payment.getId(), e);
            }
        }
    }

    private void check(Payment payment, Instant now, Duration ttl) throws IOException, InterruptedException {
        String md5 = payment.getProviderRef();
        if (md5 == null || md5.isBlank()) {
            return;
        }
        Optional<BakongClient.Transaction> found = client.checkByMd5(md5);
        if (found.isPresent()) {
            BakongClient.Transaction tx = found.get();
            WebhookEvent event = tx.currency() != null && !tx.currency().equalsIgnoreCase(payment.getCurrency())
                    ? new WebhookEvent("bakong-" + md5, md5, WebhookStatus.FAILED, null,
                            "Currency mismatch: expected " + payment.getCurrency() + " received " + tx.currency())
                    : new WebhookEvent("bakong-" + md5, md5, WebhookStatus.SUCCESS, tx.amount(), null);
            paymentService.handleProviderEvent(BakongPaymentProvider.NAME, tx.raw(), event);
            return;
        }
        if (payment.getStatus() == PaymentStatus.PENDING && payment.getCreatedAt().plus(ttl).isBefore(now)) {
            paymentService.handleProviderEvent(BakongPaymentProvider.NAME, "{\"expired\":true}",
                    new WebhookEvent("bakong-expired-" + md5, md5, WebhookStatus.FAILED, null, "QR code expired"));
        }
    }
}
