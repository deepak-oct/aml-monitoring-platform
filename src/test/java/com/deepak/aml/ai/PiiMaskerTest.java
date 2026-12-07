package com.deepak.aml.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PiiMaskerTest {

    private final PiiMasker masker = new PiiMasker();

    @Test
    void masksIbanKeepingCountryAndLastFour() {
        assertEquals("SE****1234", masker.maskIban("SE4512345678901234"));
        assertEquals("****", masker.maskIban("SE12"));
        assertEquals("****", masker.maskIban(null));
    }

    @Test
    void scrubRemovesAccountNumbers() {
        String out = masker.scrub("Paid from SE4512345678901234 to DE89370400440532013000 today");
        assertFalse(out.contains("SE45"));
        assertFalse(out.contains("DE89"));
        assertEquals("Paid from [ACCOUNT] to [ACCOUNT] today", out);
    }

    @Test
    void scrubRemovesEmailAndPhoneNumbers() {
        String out = masker.scrub("Contact anna.svensson@example.com or +46 734 982 011 or 070-123 45 67.");
        assertFalse(out.contains("@"));
        assertFalse(out.contains("734"));
        assertFalse(out.contains("123 45"));
        assertTrue(out.contains("[EMAIL]"));
        assertTrue(out.contains("[PHONE]"));
    }

    @Test
    void scrubLeavesAmountsDatesAndMaskedAccountsAlone() {
        String text = "amount: 9500.00 SEK\nbooked_at: 2026-12-02T10:15:00Z\naccount: SE****1234\nband: 9000-10000";
        assertEquals(text, masker.scrub(text));
        assertFalse(masker.containsPii(text));
    }

    @Test
    void containsPiiDetectsRawAccountNumber() {
        assertTrue(masker.containsPii("see SE4512345678901234"));
        assertFalse(masker.containsPii("nothing personal here"));
    }
}
