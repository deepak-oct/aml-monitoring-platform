package com.deepak.aml.rules;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.deepak.aml.domain.TransactionEvent;

@Component
public class LargeAmountRule implements Rule {

    public static final String CODE = "LARGE_AMOUNT";

    private final BigDecimal threshold;

    public LargeAmountRule(@Value("${aml.rules.large-amount.threshold:50000}") BigDecimal threshold) {
        this.threshold = threshold;
    }

    @Override
    public Optional<RuleHit> evaluate(TransactionEvent event, UUID accountId) {
        if (event.amount().compareTo(threshold) < 0) {
            return Optional.empty();
        }
        return Optional.of(new RuleHit(CODE, Severity.MEDIUM, Map.of(
                "amount", event.amount(),
                "threshold", threshold)));
    }
}
