package com.mori.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PhoneUtilTest {

    @Test
    void normalizesLocalFormat() {
        assertEquals("+85512345678", PhoneUtil.normalize("012 345 678"));
    }

    @Test
    void normalizesCountryCodeWithoutPlus() {
        assertEquals("+85512345678", PhoneUtil.normalize("85512345678"));
    }

    @Test
    void keepsE164() {
        assertEquals("+855123456789", PhoneUtil.normalize("+855 12 345 6789"));
    }

    @Test
    void rejectsForeignNumbers() {
        assertThrows(AppException.class, () -> PhoneUtil.normalize("+14155550100"));
    }

    @Test
    void rejectsTooShort() {
        assertThrows(AppException.class, () -> PhoneUtil.normalize("0123"));
    }

    @Test
    void rejectsBlank() {
        assertThrows(AppException.class, () -> PhoneUtil.normalize("  "));
    }
}
