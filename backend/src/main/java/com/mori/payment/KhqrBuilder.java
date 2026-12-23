package com.mori.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Builds a dynamic (fixed amount, expiring) KHQR payload following the EMV merchant-presented QR layout that
 * Bakong KHQR uses, and the MD5 of it that Bakong's transaction check is keyed on.
 *
 * <p>Layout: 00 format, 01 dynamic, 29 individual or 30 merchant account, 52 category, 53 currency, 54 amount,
 * 58 country, 59 name, 60 city, 62 bill number, 99 created/expiry timestamps, 63 CRC.
 */
public final class KhqrBuilder {

    public record Merchant(String accountId, boolean merchantAccount, String merchantId, String acquiringBank,
                           String name, String city) {
    }

    private static final String CATEGORY_CODE = "5999";

    private KhqrBuilder() {
    }

    /** Validates the settings that go into every QR, so a bad configuration fails at startup, not at checkout. */
    public static void validate(Merchant m) {
        ascii("account id", m.accountId(), 1, 32);
        ascii("merchant name", m.name(), 1, 25);
        ascii("merchant city", m.city(), 1, 15);
        if (m.merchantAccount()) {
            ascii("merchant id", m.merchantId(), 1, 32);
            ascii("acquiring bank", m.acquiringBank(), 1, 32);
        }
    }

    public static String dynamicQr(Merchant merchant, BigDecimal amount, String currency, String billNumber,
                                   Instant created, Instant expires) {
        validate(merchant);
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        if (!expires.isAfter(created)) {
            throw new IllegalArgumentException("Expiry must be after creation");
        }
        String currencyCode;
        String amountText;
        switch (currency) {
            case "USD" -> {
                currencyCode = "840";
                amountText = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
            }
            case "KHR" -> {
                currencyCode = "116";
                amountText = amount.setScale(0, RoundingMode.HALF_UP).toPlainString();
            }
            default -> throw new IllegalArgumentException("KHQR supports USD and KHR, not " + currency);
        }
        String bill = billNumber == null ? "" : billNumber.replaceAll("[^A-Za-z0-9-]", "");
        if (bill.length() > 25) {
            bill = bill.substring(bill.length() - 25);
        }

        StringBuilder qr = new StringBuilder();
        qr.append(tlv("00", "01"));
        qr.append(tlv("01", "12"));
        if (merchant.merchantAccount()) {
            qr.append(tlv("30", tlv("00", merchant.accountId()) + tlv("01", merchant.merchantId())
                    + tlv("02", merchant.acquiringBank())));
        } else {
            qr.append(tlv("29", tlv("00", merchant.accountId())));
        }
        qr.append(tlv("52", CATEGORY_CODE));
        qr.append(tlv("53", currencyCode));
        qr.append(tlv("54", amountText));
        qr.append(tlv("58", "KH"));
        qr.append(tlv("59", merchant.name()));
        qr.append(tlv("60", merchant.city()));
        if (!bill.isEmpty()) {
            qr.append(tlv("62", tlv("01", bill)));
        }
        qr.append(tlv("99", tlv("00", Long.toString(created.toEpochMilli()))
                + tlv("01", Long.toString(expires.toEpochMilli()))));
        qr.append("6304");
        qr.append(crc16(qr.toString()));
        return qr.toString();
    }

    /** MD5 (lowercase hex) of the whole QR string: the key for Bakong's check_transaction_by_md5. */
    public static String md5(String qr) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(qr.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }

    /** CRC-16/CCITT-FALSE (polynomial 0x1021, initial value 0xFFFF) as four uppercase hex digits. */
    static String crc16(String data) {
        int crc = 0xFFFF;
        for (byte b : data.getBytes(StandardCharsets.US_ASCII)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) : (crc << 1);
                crc &= 0xFFFF;
            }
        }
        return String.format("%04X", crc);
    }

    static String tlv(String tag, String value) {
        if (value.length() > 99) {
            throw new IllegalArgumentException("Value too long for tag " + tag);
        }
        return tag + String.format("%02d", value.length()) + value;
    }

    private static void ascii(String field, String value, int min, int max) {
        if (value == null || value.length() < min || value.length() > max) {
            throw new IllegalArgumentException("Bakong " + field + " must be " + min + " to " + max + " characters");
        }
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < 0x20 || value.charAt(i) > 0x7E) {
                throw new IllegalArgumentException("Bakong " + field + " must use plain ASCII characters only");
            }
        }
    }
}
