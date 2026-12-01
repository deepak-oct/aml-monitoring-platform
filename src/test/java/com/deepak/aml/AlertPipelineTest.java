package com.deepak.aml;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.deepak.aml.domain.Direction;
import com.deepak.aml.domain.Scenario;
import com.deepak.aml.domain.TransactionEvent;
import com.deepak.aml.generator.TransactionGenerator;
import com.deepak.aml.messaging.TransactionProducer;

/** End to end: generator -> Kafka -> consumer -> rules -> alerts in PostgreSQL. */
class AlertPipelineTest extends AbstractIntegrationTest {

    @Autowired
    TransactionGenerator generator;
    @Autowired
    TransactionProducer producer;
    @Autowired
    JdbcTemplate jdbc;

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    private void publish(List<TransactionEvent> events) {
        events.forEach(producer::send);
        producer.flush();
    }

    @Test
    void structuringScenarioRaisesStructuringAlerts() {
        publish(generator.generateScenario(Scenario.STRUCTURING, new Random(1), Instant.now()));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertTrue(count("select count(*) from alerts where rule_code = 'STRUCTURING'") >= 1));
    }

    @Test
    void rapidMovementScenarioRaisesRapidMovementAlert() {
        publish(generator.generateScenario(Scenario.RAPID_MOVEMENT, new Random(2), Instant.now()));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertTrue(count("select count(*) from alerts where rule_code = 'RAPID_MOVEMENT'") >= 1));
    }

    @Test
    void duplicateDeliveryDoesNotCreateDuplicateAlerts() {
        TransactionEvent risky = generator
                .generateScenario(Scenario.HIGH_RISK_COUNTRY, new Random(3), Instant.now()).get(0);
        // Marker on the same account (same key = same partition = processed after the duplicates)
        TransactionEvent marker = new TransactionEvent(UUID.randomUUID(), risky.accountIban(), "SE0000000000",
                "SE", new BigDecimal("10.00"), risky.currency(), Direction.IN, Instant.now(), Scenario.NORMAL);

        publish(List.of(risky, risky, marker));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertEquals(1, count("select count(*) from transactions where id = ?", marker.id())));

        assertEquals(1, count("select count(*) from transactions where id = ?", risky.id()));
        assertEquals(1, count("select count(*) from alerts where transaction_id = ?", risky.id()));
    }
}
