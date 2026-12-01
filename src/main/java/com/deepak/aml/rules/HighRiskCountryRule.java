package com.deepak.aml.rules;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.deepak.aml.domain.TransactionEvent;

@Component
public class HighRiskCountryRule implements Rule {

    public static final String CODE = "HIGH_RISK_COUNTRY";

    private final Set<String> highRiskCountries;

    public HighRiskCountryRule(
            @Value("${aml.rules.high-risk-countries:IR,KP,MM}") List<String> highRiskCountries) {
        this.highRiskCountries = Set.copyOf(highRiskCountries);
    }

    @Override
    public Optional<RuleHit> evaluate(TransactionEvent event, UUID accountId) {
        if (!highRiskCountries.contains(event.counterpartyCountry())) {
            return Optional.empty();
        }
        return Optional.of(new RuleHit(CODE, Severity.MEDIUM, Map.of(
                "counterpartyCountry", event.counterpartyCountry(),
                "amount", event.amount())));
    }
}
