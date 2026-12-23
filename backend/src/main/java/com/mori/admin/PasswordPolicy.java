package com.mori.admin;

import com.mori.common.AppException;

/** Password rules for back-office accounts: at least 10 characters with a letter and a digit. */
public final class PasswordPolicy {

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        boolean ok = password != null && password.length() >= 10 && password.length() <= 100
                && password.chars().anyMatch(Character::isLetter)
                && password.chars().anyMatch(Character::isDigit);
        if (!ok) {
            throw AppException.badRequest("WEAK_PASSWORD",
                    "Password must be 10 to 100 characters and include a letter and a digit");
        }
    }
}
