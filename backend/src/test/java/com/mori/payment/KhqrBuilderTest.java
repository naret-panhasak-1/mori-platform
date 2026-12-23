package com.mori.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KhqrBuilderTest {

    private static final Instant CREATED = Instant.parse("2026-10-12T03:00:00Z");
    private static final Instant EXPIRES = Instant.parse("2026-10-12T03:10:00Z");

    private static final KhqrBuilder.Merchant MERCHANT =
            new KhqrBuilder.Merchant("mori@bank", true, "123456", "Example Bank", "MORI", "Phnom Penh");
    private static final KhqrBuilder.Merchant INDIVIDUAL =
            new KhqrBuilder.Merchant("naret@bank", false, null, null, "MORI", "Phnom Penh");

    /** Splits a TLV string into tag -> value (top level only). */
    private static Map<String, String> parse(String tlv) {
        Map<String, String> fields = new LinkedHashMap<>();
        int i = 0;
        while (i < tlv.length()) {
            String tag = tlv.substring(i, i + 2);
            int len = Integer.parseInt(tlv.substring(i + 2, i + 4));
            fields.put(tag, tlv.substring(i + 4, i + 4 + len));
            i += 4 + len;
        }
        return fields;
    }

    @Test
    void crcMatchesTheStandardCheckValue() {
        // CRC-16/CCITT-FALSE of "123456789" is 0x29B1.
        assertEquals("29B1", KhqrBuilder.crc16("123456789"));
    }

    @Test
    void buildsAValidDynamicMerchantQr() {
        String qr = KhqrBuilder.dynamicQr(MERCHANT, new BigDecimal("4.5"), "USD", "MORI-0001", CREATED, EXPIRES);
        Map<String, String> f = parse(qr);

        assertEquals("01", f.get("00"));
        assertEquals("12", f.get("01"));
        assertEquals("840", f.get("53"));
        assertEquals("4.50", f.get("54"));
        assertEquals("KH", f.get("58"));
        assertEquals("MORI", f.get("59"));
        assertEquals("Phnom Penh", f.get("60"));
        assertEquals("0109MORI-0001", f.get("62"));
        Map<String, String> account = parse(f.get("30"));
        assertEquals("mori@bank", account.get("00"));
        assertEquals("123456", account.get("01"));
        assertEquals("Example Bank", account.get("02"));
        Map<String, String> times = parse(f.get("99"));
        assertEquals(Long.toString(CREATED.toEpochMilli()), times.get("00"));
        assertEquals(Long.toString(EXPIRES.toEpochMilli()), times.get("01"));
    }

    @Test
    void theCrcCoversEverythingBeforeIt() {
        String qr = KhqrBuilder.dynamicQr(MERCHANT, new BigDecimal("4.50"), "USD", "A1", CREATED, EXPIRES);
        int crcStart = qr.length() - 4;
        assertEquals("6304", qr.substring(crcStart - 4, crcStart));
        assertEquals(KhqrBuilder.crc16(qr.substring(0, crcStart)), qr.substring(crcStart));
    }

    @Test
    void individualAccountsUseTag29() {
        Map<String, String> f = parse(KhqrBuilder.dynamicQr(INDIVIDUAL, BigDecimal.ONE, "USD", null, CREATED, EXPIRES));
        assertTrue(f.containsKey("29"));
        assertEquals("naret@bank", parse(f.get("29")).get("00"));
        assertTrue(!f.containsKey("62"));
    }

    @Test
    void khrAmountsHaveNoDecimals() {
        Map<String, String> f = parse(KhqrBuilder.dynamicQr(MERCHANT, new BigDecimal("12000.4"), "KHR", "A1", CREATED, EXPIRES));
        assertEquals("116", f.get("53"));
        assertEquals("12000", f.get("54"));
    }

    @Test
    void md5IsLowercaseHexOfTheWholeString() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", KhqrBuilder.md5("abc"));
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class,
                () -> KhqrBuilder.dynamicQr(MERCHANT, BigDecimal.ZERO, "USD", "A1", CREATED, EXPIRES));
        assertThrows(IllegalArgumentException.class,
                () -> KhqrBuilder.dynamicQr(MERCHANT, BigDecimal.ONE, "THB", "A1", CREATED, EXPIRES));
        assertThrows(IllegalArgumentException.class,
                () -> KhqrBuilder.dynamicQr(MERCHANT, BigDecimal.ONE, "USD", "A1", EXPIRES, CREATED));
        assertThrows(IllegalArgumentException.class, () -> KhqrBuilder.validate(
                new KhqrBuilder.Merchant("mori@bank", true, "1", "Bank", "មរី", "Phnom Penh")));
        assertThrows(IllegalArgumentException.class, () -> KhqrBuilder.validate(
                new KhqrBuilder.Merchant("mori@bank", true, "1", "Bank", "A".repeat(26), "Phnom Penh")));
    }

    @Test
    void thePayloadNeverContainsAnythingButAscii() {
        String qr = KhqrBuilder.dynamicQr(MERCHANT, BigDecimal.TEN, "USD", "MORI 12/34", CREATED, EXPIRES);
        assertTrue(qr.chars().allMatch(c -> c >= 0x20 && c <= 0x7E));
        assertEquals("0108MORI1234", parse(parse(qr).get("62")).entrySet().stream()
                .map(e -> e.getKey() + String.format("%02d", e.getValue().length()) + e.getValue()).findFirst().orElse(""));
    }
}
