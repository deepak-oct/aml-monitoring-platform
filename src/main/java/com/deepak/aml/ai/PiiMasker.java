package com.deepak.aml.ai;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Removes personal data from text before it leaves the application.
 * This is a second safety net: the prompt is built from structured facts that already
 * exclude names, and this class catches account numbers, e-mail addresses and phone numbers
 * that might still slip in (for example through a free-text field added later).
 */
@Component
public class PiiMasker {

    private static final Pattern IBAN = Pattern.compile("\\b[A-Z]{2}\\d{2}[A-Z0-9]{10,30}\\b");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE_INTL = Pattern.compile("\\+\\d[\\d\\s-]{7,}\\d");
    private static final Pattern PHONE_LOCAL = Pattern.compile("\\b0\\d{1,3}[ -]\\d{2,3}[ -]?\\d{2}[ -]?\\d{2}\\b");

    /** "SE4512345678901234" becomes "SE****1234". */
    public String maskIban(String iban) {
        if (iban == null || iban.length() <= 6) {
            return "****";
        }
        return iban.substring(0, 2) + "****" + iban.substring(iban.length() - 4);
    }

    public String scrub(String text) {
        if (text == null) {
            return "";
        }
        String out = IBAN.matcher(text).replaceAll("[ACCOUNT]");
        out = EMAIL.matcher(out).replaceAll("[EMAIL]");
        out = PHONE_INTL.matcher(out).replaceAll("[PHONE]");
        out = PHONE_LOCAL.matcher(out).replaceAll("[PHONE]");
        return out;
    }

    public boolean containsPii(String text) {
        if (text == null) {
            return false;
        }
        return IBAN.matcher(text).find() || EMAIL.matcher(text).find()
                || PHONE_INTL.matcher(text).find() || PHONE_LOCAL.matcher(text).find();
    }
}
