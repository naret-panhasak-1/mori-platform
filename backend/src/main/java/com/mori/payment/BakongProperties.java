package com.mori.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Bakong KHQR settings (prefix mori.payment.bakong). Only read when mori.payment.provider=bakong.
 *
 * @param baseUrl        https://api-bakong.nbc.gov.kh (production) or https://sit-api-bakong.nbc.gov.kh (sandbox)
 * @param apiToken       Bakong Open API token issued to your registered account (sent as a Bearer token)
 * @param accountId      your Bakong account id, for example merchant@bank
 * @param accountType    INDIVIDUAL or MERCHANT
 * @param merchantId     MERCHANT accounts only: the merchant id given by your bank
 * @param acquiringBank  MERCHANT accounts only: the acquiring bank name
 * @param merchantName   shown to the customer when they pay (ASCII, at most 25 characters)
 * @param merchantCity   ASCII, at most 15 characters
 * @param qrTtlMinutes   how long a payment QR can be paid
 * @param pollIntervalMs how often pending payments are checked with Bakong
 */
@ConfigurationProperties(prefix = "mori.payment.bakong")
public record BakongProperties(
        @DefaultValue("https://api-bakong.nbc.gov.kh") String baseUrl,
        String apiToken,
        String accountId,
        @DefaultValue("MERCHANT") String accountType,
        String merchantId,
        String acquiringBank,
        @DefaultValue("MORI") String merchantName,
        @DefaultValue("Phnom Penh") String merchantCity,
        @DefaultValue("10") int qrTtlMinutes,
        @DefaultValue("5000") long pollIntervalMs) {

    public boolean merchantAccount() {
        return "MERCHANT".equalsIgnoreCase(accountType);
    }
}
