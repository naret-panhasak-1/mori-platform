package com.mori.admin;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mori.common.AppException;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    @Test
    void acceptsLongPasswordWithLetterAndDigit() {
        assertDoesNotThrow(() -> PasswordPolicy.validate("correct-horse-9"));
    }

    @Test
    void rejectsShortPassword() {
        assertEquals("WEAK_PASSWORD", assertThrows(AppException.class, () -> PasswordPolicy.validate("abc123")).getCode());
    }

    @Test
    void rejectsPasswordWithoutDigit() {
        assertThrows(AppException.class, () -> PasswordPolicy.validate("onlyletterspassword"));
    }

    @Test
    void rejectsPasswordWithoutLetter() {
        assertThrows(AppException.class, () -> PasswordPolicy.validate("1234567890123"));
    }

    @Test
    void rejectsNull() {
        assertThrows(AppException.class, () -> PasswordPolicy.validate(null));
    }
}
