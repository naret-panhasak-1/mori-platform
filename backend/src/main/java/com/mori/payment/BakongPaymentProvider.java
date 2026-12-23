package com.mori.payment;

import com.mori.common.AppException;
import com.mori.order.Order;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Bakong KHQR. initiate() builds a dynamic QR for the exact amount; the QR's MD5 is the provider reference.
 * Bakong does not call us back, so {@link BakongPaymentPoller} asks Bakong about pending payments and settles them
 * through the same verified path as a webhook.
 */
@Component
@ConditionalOnProperty(name = "mori.payment.provider", havingValue = "bakong")
public class BakongPaymentProvider implements PaymentProvider {

    public static final String NAME = "bakong";

    private final BakongProperties props;
    private final KhqrBuilder.Merchant merchant;

    public BakongPaymentProvider(BakongProperties props) {
        this.props = props;
        if (props.apiToken() == null || props.apiToken().isBlank()) {
            throw new IllegalStateException("mori.payment.bakong.api-token (BAKONG_API_TOKEN) is required");
        }
        this.merchant = new KhqrBuilder.Merchant(props.accountId(), props.merchantAccount(), props.merchantId(),
                props.acquiringBank(), props.merchantName(), props.merchantCity());
        KhqrBuilder.validate(merchant);
        if (props.qrTtlMinutes() < 1 || props.qrTtlMinutes() > 60) {
            throw new IllegalStateException("mori.payment.bakong.qr-ttl-minutes must be between 1 and 60");
        }
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Initiation initiate(Payment payment, Order order) {
        Instant now = Instant.now();
        String qr = KhqrBuilder.dynamicQr(merchant, payment.getAmount(), payment.getCurrency(),
                order.getOrderNumber(), now, now.plus(Duration.ofMinutes(props.qrTtlMinutes())));
        return new Initiation(KhqrBuilder.md5(qr), qr);
    }

    @Override
    public WebhookEvent parseWebhook(String rawBody, Map<String, String> headers) {
        throw AppException.notFound("WEBHOOK_NOT_SUPPORTED", "Bakong does not send webhooks");
    }
}
