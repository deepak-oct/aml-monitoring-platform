package com.deepak.aml.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.deepak.aml.ai.OutputGuard.GuardResult;

class OutputGuardTest {

    private final OutputGuard guard = new OutputGuard(new PiiMasker());
    private static final String FACTS = "amount: 9500.00 SEK\nevidence:\n  band: 9000-10000\n  totalAmount: 76000.00";

    @Test
    void acceptsAnOrdinaryExplanation() {
        GuardResult r = guard.check("""
                What was flagged
                Several transfers of 9,500 SEK just below the 10,000 band were made in one day.
                Why it may matter
                This pattern can indicate structuring, although there may be innocent explanations.
                Suggested checks for the analyst
                Compare with the customer's usual payments.
                """, FACTS);
        assertTrue(r.allowed());
        assertTrue(r.warnings().isEmpty());
    }

    @Test
    void blocksEmptyOutput() {
        assertFalse(guard.check("   ", FACTS).allowed());
        assertFalse(guard.check(null, FACTS).allowed());
    }

    @Test
    void blocksLeakedAccountNumber() {
        GuardResult r = guard.check("The account SE4512345678901234 sent the money.", FACTS);
        assertFalse(r.allowed());
    }

    @Test
    void blocksAccusationsAndDecisions() {
        assertFalse(guard.check("The customer is guilty of laundering.", FACTS).allowed());
        assertFalse(guard.check("This is confirmed money laundering.", FACTS).allowed());
        assertFalse(guard.check("You should freeze the account now.", FACTS).allowed());
        assertFalse(guard.check("Please close this alert.", FACTS).allowed());
        assertFalse(guard.check("You must file a SAR.", FACTS).allowed());
    }

    @Test
    void doesNotBlockNeutralWordingThatMentionsReview() {
        assertTrue(guard.check("An analyst may decide whether the alert can be closed after review.", FACTS).allowed());
    }

    @Test
    void warnsAboutNumbersThatAreNotInTheFacts() {
        GuardResult r = guard.check("The customer moved 87,500 SEK last week.", FACTS);
        assertTrue(r.allowed());
        assertEquals(1, r.warnings().size());
        assertTrue(r.warnings().get(0).contains("87500"));
    }

    @Test
    void numbersAreComparedAfterNormalising() {
        assertEquals("9500", OutputGuard.normalise("9,500.00"));
        assertEquals("9500.5", OutputGuard.normalise("9500.50"));
        assertTrue(OutputGuard.numbersIn("9,500.00 and 10,000, and 12").contains("9500"));
        assertTrue(OutputGuard.numbersIn("9,500.00 and 10,000, and 12").contains("10000"));
        assertFalse(OutputGuard.numbersIn("9,500.00 and 10,000, and 12").contains("12"));
    }

    @Test
    void blocksVeryLongOutput() {
        assertFalse(guard.check("word ".repeat(600), FACTS).allowed());
    }
}
