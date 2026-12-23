package com.mori.common;

import java.util.regex.Pattern;

/** Normalizes Cambodian phone numbers to E.164 (+855...). */
public final class PhoneUtil {

    private static final Pattern KH_E164 = Pattern.compile("^\\+855[1-9]\\d{7,8}$");

    private PhoneUtil() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw AppException.badRequest("INVALID_PHONE", "Phone number is required");
        }
        String s = raw.replaceAll("[\\s\\-().]", "");
        if (s.startsWith("00")) {
            s = "+" + s.substring(2);
        } else if (s.startsWith("855")) {
            s = "+" + s;
        } else if (s.startsWith("0")) {
            s = "+855" + s.substring(1);
        }
        if (!KH_E164.matcher(s).matches()) {
            throw AppException.badRequest("INVALID_PHONE", "Enter a valid Cambodian phone number");
        }
        return s;
    }
}
