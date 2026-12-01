package com.deepak.aml.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.deepak.aml.domain.Direction;
import com.deepak.aml.domain.TransactionEvent;
import com.deepak.aml.persistence.TransactionRepository;

/** Fires when a large outgoing payment closely matches a recent incoming one (pass-through). */
@Component
public class RapidMovementRule implements Rule {

    public static final String CODE = "RAPID_MOVEMENT";

    private final TransactionRepository transactions;
    private final BigDecimal minAmount;
    private final BigDecimal minRetainedRatio;
    private final Duration window;

    public RapidMovementRule(
            TransactionRepository transactions,
            @Value("${aml.rules.rapid-movement.min-amount:10000}") BigDecimal minAmount,
            @Value("${aml.rules.rapid-movement.min-ratio:0.90}") BigDecimal minRetainedRatio,
            @Value("${aml.rules.rapid-movement.window-minutes:30}") long windowMinutes) {
        this.transactions = transactions;
        this.minAmount = minAmount;
        this.minRetainedRatio = minRetainedRatio;
        this.window = Duration.ofMinutes(windowMinutes);
    }

    @Override
    public Optional<RuleHit> evaluate(TransactionEvent event, UUID accountId) {
        if (event.direction() != Direction.OUT || event.amount().compareTo(minAmount) < 0) {
            return Optional.empty();
        }
        Instant from = event.bookedAt().minus(window);
        // inflow must be at least the outflow, and the outflow at least min-ratio of the inflow
        BigDecimal maxInflow = event.amount().divide(minRetainedRatio, 2, RoundingMode.HALF_UP);
        Optional<BigDecimal> inflow = transactions.findMatchingInflow(
                accountId, from, event.bookedAt(), event.amount(), maxInflow);
        return inflow.map(in -> new RuleHit(CODE, Severity.HIGH, Map.of(
                "inflowAmount", in,
                "outflowAmount", event.amount(),
                "windowMinutes", window.toMinutes())));
    }
}
