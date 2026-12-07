package com.deepak.aml.ai;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Repository
public class JdbcAlertContextSource implements AlertContextSource {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public JdbcAlertContextSource(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public Optional<AlertContext> load(UUID alertId) {
        // Note: the customer name is deliberately not selected.
        List<AlertContext> rows = jdbc.query("""
                select a.id, a.rule_code, a.severity, a.evidence::text as evidence,
                       t.amount, t.currency, t.direction, t.counterparty_country, t.booked_at,
                       ac.iban, c.risk_score
                from alerts a
                join transactions t on t.id = a.transaction_id
                join accounts ac    on ac.id = t.account_id
                join customers c    on c.id = ac.customer_id
                where a.id = ?
                """,
                (rs, i) -> new AlertContext(
                        rs.getObject("id", UUID.class), rs.getString("rule_code"), rs.getString("severity"),
                        parse(rs.getString("evidence")), rs.getBigDecimal("amount"), rs.getString("currency"),
                        rs.getString("direction"), rs.getString("counterparty_country"),
                        rs.getObject("booked_at", OffsetDateTime.class).toInstant(), rs.getString("iban"),
                        rs.getInt("risk_score")),
                alertId);
        return rows.stream().findFirst();
    }

    private Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return new TreeMap<>(mapper.readValue(json, new TypeReference<Map<String, Object>>() {
            }));
        } catch (JsonProcessingException e) {
            return Map.of();
        }
    }
}
