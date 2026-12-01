package com.deepak.aml.rules;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.deepak.aml.domain.TransactionEvent;
import com.deepak.aml.persistence.TransactionRepository;
import com.deepak.aml.persistence.TransactionRepository.BandStats;

/**
 * Fires when an account has many transfers just under a reporting threshold within a window.
 * The window is centred on the transaction's own booking time, so it still works when
 * events arrive slightly out of order.
 */
@Component
public class StructuringRule implements Rule {

    public static final String CODE = "STRUCTURING";

    private final TransactionRepository transactions;
    private final BigDecimal lower;
    private final BigDecimal upper;
    private final int minCount;
    private final Duration window;

    public StructuringRule(
            TransactionRepository transactions,
            @Value("${aml.rules.structuring.band-lower:9000}") BigDecimal lower,
            @Value("${aml.rules.structuring.band-upper:10000}") BigDecimal upper,
            @Value("${aml.rules.structuring.min-count:5}") int minCount,
            @Value("${aml.rules.structuring.window-hours:24}") long windowHours) {
        this.transactions = transactions;
        this.lower = lower;
        this.upper = upper;
        this.minCount = minCount;
        this.window = Duration.ofHours(windowHours);
    }

    @Override
    public Optional<RuleHit> evaluate(TransactionEvent event, UUID accountId) {
        if (event.amount().compareTo(lower) < 0 || event.amount().compareTo(upper) >= 0) {
            return Optional.empty();
        }
        Instant from = event.bookedAt().minus(window);
        Instant to = event.bookedAt().plus(window);
        BandStats stats = transactions.statsInBand(accountId, event.direction(), lower, upper, from, to);
        if (stats.count() < minCount) {
            return Optional.empty();
        }
        return Optional.of(new RuleHit(CODE, Severity.HIGH, Map.of(
                "transfersInWindow", stats.count(),
                "totalAmount", stats.total(),
                "windowHours", window.toHours(),
                "band", lower + "-" + upper)));
    }
}
