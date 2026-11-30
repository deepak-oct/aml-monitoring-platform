package com.deepak.aml.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.deepak.aml.domain.Direction;
import com.deepak.aml.domain.Scenario;
import com.deepak.aml.domain.TransactionEvent;

class TransactionGeneratorTest {

    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    private static final List<String> HIGH_RISK = List.of("IR", "KP", "MM");

    private final SyntheticAccountPool pool = new SyntheticAccountPool(20);
    private final TransactionGenerator generator = new TransactionGenerator(pool, HIGH_RISK);

    @Test
    void poolIsReproducible() {
        assertEquals(new SyntheticAccountPool(20).accounts(), pool.accounts());
    }

    @Test
    void sameSeedGivesSameEvents() {
        List<TransactionEvent> a = generator.generate(300, new Random(7), NOW);
        List<TransactionEvent> b = generator.generate(300, new Random(7), NOW);
        assertEquals(a, b);
    }

    @Test
    void generatesAtLeastRequestedNumberOfEvents() {
        assertTrue(generator.generate(250, new Random(1), NOW).size() >= 250);
    }

    @Test
    void structuringStaysJustBelowThreshold() {
        List<TransactionEvent> events = generator.generateScenario(Scenario.STRUCTURING, new Random(1), NOW);
        assertTrue(events.size() >= 8 && events.size() <= 12);
        String iban = events.get(0).accountIban();
        for (TransactionEvent e : events) {
            assertEquals(iban, e.accountIban());
            assertTrue(e.amount().compareTo(new BigDecimal("9000")) >= 0);
            assertTrue(e.amount().compareTo(new BigDecimal("10000")) < 0);
        }
    }

    @Test
    void rapidMovementSendsOutAlmostWhatCameIn() {
        List<TransactionEvent> events = generator.generateScenario(Scenario.RAPID_MOVEMENT, new Random(3), NOW);
        assertEquals(2, events.size());
        TransactionEvent in = events.get(0);
        TransactionEvent out = events.get(1);
        assertEquals(Direction.IN, in.direction());
        assertEquals(Direction.OUT, out.direction());
        assertEquals(in.accountIban(), out.accountIban());
        assertTrue(out.bookedAt().isAfter(in.bookedAt()));
        assertTrue(out.amount().compareTo(in.amount()) <= 0);
        assertTrue(out.amount().compareTo(in.amount().multiply(new BigDecimal("0.96"))) > 0);
    }

    @Test
    void highRiskScenarioUsesConfiguredCountries() {
        TransactionEvent e = generator.generateScenario(Scenario.HIGH_RISK_COUNTRY, new Random(5), NOW).get(0);
        assertTrue(HIGH_RISK.contains(e.counterpartyCountry()));
    }
}
