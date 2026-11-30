package com.deepak.aml.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** The message published to the Kafka "transactions" topic. */
public record TransactionEvent(
        UUID id,
        String accountIban,
        String counterpartyAccount,
        String counterpartyCountry,
        BigDecimal amount,
        String currency,
        Direction direction,
        Instant bookedAt,
        Scenario scenario) {
}
