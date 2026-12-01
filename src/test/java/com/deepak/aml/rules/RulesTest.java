package com.deepak.aml.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.deepak.aml.domain.Direction;
import com.deepak.aml.domain.Scenario;
import com.deepak.aml.domain.TransactionEvent;
import com.deepak.aml.persistence.TransactionRepository;
import com.deepak.aml.persistence.TransactionRepository.BandStats;

class RulesTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final TransactionRepository repo = mock(TransactionRepository.class);

    private static TransactionEvent tx(String country, String amount, Direction direction) {
        return new TransactionEvent(UUID.randomUUID(), "SE0000000000000000000001", "XX00", country,
                new BigDecimal(amount), "SEK", direction, NOW, Scenario.NORMAL);
    }

    @Test
    void highRiskCountryFiresOnlyForListedCountries() {
        HighRiskCountryRule rule = new HighRiskCountryRule(List.of("IR", "KP"));
        assertTrue(rule.evaluate(tx("IR", "100.00", Direction.OUT), ACCOUNT).isPresent());
        assertTrue(rule.evaluate(tx("SE", "100.00", Direction.OUT), ACCOUNT).isEmpty());
    }

    @Test
    void largeAmountFiresAtThreshold() {
        LargeAmountRule rule = new LargeAmountRule(new BigDecimal("50000"));
        assertTrue(rule.evaluate(tx("SE", "50000.00", Direction.OUT), ACCOUNT).isPresent());
        assertTrue(rule.evaluate(tx("SE", "49999.99", Direction.OUT), ACCOUNT).isEmpty());
    }

    @Test
    void structuringFiresFromFiveTransfersInBand() {
        StructuringRule rule = new StructuringRule(repo, new BigDecimal("9000"), new BigDecimal("10000"), 5, 24);
        when(repo.statsInBand(any(), any(), any(), any(), any(), any()))
                .thenReturn(new BandStats(4, new BigDecimal("37000.00")));
        assertTrue(rule.evaluate(tx("SE", "9500.00", Direction.OUT), ACCOUNT).isEmpty());

        when(repo.statsInBand(any(), any(), any(), any(), any(), any()))
                .thenReturn(new BandStats(5, new BigDecimal("46000.00")));
        Optional<RuleHit> hit = rule.evaluate(tx("SE", "9500.00", Direction.OUT), ACCOUNT);
        assertTrue(hit.isPresent());
        assertEquals(Severity.HIGH, hit.get().severity());
    }

    @Test
    void structuringIgnoresAmountsOutsideTheBand() {
        StructuringRule rule = new StructuringRule(repo, new BigDecimal("9000"), new BigDecimal("10000"), 5, 24);
        assertTrue(rule.evaluate(tx("SE", "8999.99", Direction.OUT), ACCOUNT).isEmpty());
        assertTrue(rule.evaluate(tx("SE", "10000.00", Direction.OUT), ACCOUNT).isEmpty());
        verifyNoInteractions(repo);
    }

    @Test
    void rapidMovementFiresWhenMatchingInflowExists() {
        RapidMovementRule rule = new RapidMovementRule(repo, new BigDecimal("10000"), new BigDecimal("0.90"), 30);
        when(repo.findMatchingInflow(eq(ACCOUNT), any(), any(), any(), any()))
                .thenReturn(Optional.of(new BigDecimal("50000.00")));
        assertTrue(rule.evaluate(tx("SE", "49000.00", Direction.OUT), ACCOUNT).isPresent());

        when(repo.findMatchingInflow(eq(ACCOUNT), any(), any(), any(), any())).thenReturn(Optional.empty());
        assertTrue(rule.evaluate(tx("SE", "49000.00", Direction.OUT), ACCOUNT).isEmpty());
    }

    @Test
    void rapidMovementIgnoresIncomingAndSmallPayments() {
        RapidMovementRule rule = new RapidMovementRule(repo, new BigDecimal("10000"), new BigDecimal("0.90"), 30);
        assertTrue(rule.evaluate(tx("SE", "49000.00", Direction.IN), ACCOUNT).isEmpty());
        assertTrue(rule.evaluate(tx("SE", "500.00", Direction.OUT), ACCOUNT).isEmpty());
        verifyNoInteractions(repo);
    }
}
