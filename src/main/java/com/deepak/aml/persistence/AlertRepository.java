package com.deepak.aml.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.deepak.aml.rules.RuleHit;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Repository
public class AlertRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AlertRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    /**
     * Stores the alert unless one already exists for this transaction and rule.
     * Every new alert also gets an audit log entry.
     */
    public Optional<UUID> insertIfAbsent(UUID transactionId, RuleHit hit) {
        String evidenceJson = toJson(hit);
        List<UUID> created = jdbc.query("""
                insert into alerts (transaction_id, rule_code, severity, evidence)
                values (?, ?, ?, cast(? as jsonb))
                on conflict (transaction_id, rule_code) do nothing
                returning id
                """,
                (rs, i) -> rs.getObject("id", UUID.class),
                transactionId, hit.ruleCode(), hit.severity().name(), evidenceJson);

        Optional<UUID> alertId = created.stream().findFirst();
        alertId.ifPresent(id -> jdbc.update("""
                insert into audit_log (event_type, entity_type, entity_id, payload)
                values ('ALERT_CREATED', 'ALERT', ?, cast(? as jsonb))
                """, id.toString(), evidenceJson));
        return alertId;
    }

    private String toJson(RuleHit hit) {
        try {
            return objectMapper.writeValueAsString(hit.evidence());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise alert evidence", e);
        }
    }
}
