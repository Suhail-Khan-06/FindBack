package com.findback.report;

import com.findback.common.ApiException;
import java.util.regex.Pattern;

/**
 * Rejects text that would publish private contact or identity details (emails, phone numbers,
 * long ID-like digit sequences) in a report's public fields. Identifying details belong in the
 * finder's private notes or the claim conversation instead.
 */
public final class SensitiveDataGuard {

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    /** Seven or more digits, optionally separated by spaces, dots or hyphens (phones, roll and ID numbers). */
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<![\\w])\\+?\\d(?:[\\s.-]?\\d){6,}(?![\\w])");

    private SensitiveDataGuard() {}

    public static boolean containsSensitiveData(String text) {
        return text != null && (EMAIL.matcher(text).find() || LONG_NUMBER.matcher(text).find());
    }

    public static void requireNoSensitiveData(String field, String text) {
        if (containsSensitiveData(text)) {
            throw ApiException.badRequest("SENSITIVE_DATA",
                    "The " + field + " looks like it contains a phone number, email or ID number. "
                            + "Remove it from public fields; use private notes or the claim chat instead.");
        }
    }
}
