package com.deepak.aml.ai;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * The facts about one alert that may be shown to a language model.
 * Customer names are deliberately NOT part of this record (data minimisation).
 * The raw account number is here only so it can be masked before use.
 */
public record AlertContext(
        UUID alertId,
        String ruleCode,
        String severity,
        Map<String, Object> evidence,
        BigDecimal amount,
        String currency,
        String direction,
        String counterpartyCountry,
        Instant bookedAt,
        String accountIban,
        int customerRiskScore) {
}
