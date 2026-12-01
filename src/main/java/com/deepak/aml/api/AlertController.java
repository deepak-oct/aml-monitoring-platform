package com.deepak.aml.api;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    public record AlertView(String id, String ruleCode, String severity, String status,
            OffsetDateTime createdAt, String accountIban, BigDecimal amount, String currency,
            String direction, String scenario, String evidence) {
    }

    private final JdbcTemplate jdbc;

    public AlertController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Example: GET /api/alerts?status=OPEN&limit=20 */
    @GetMapping
    public List<AlertView> list(@RequestParam(defaultValue = "OPEN") String status,
            @RequestParam(defaultValue = "50") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return jdbc.query("""
                select a.id, a.rule_code, a.severity, a.status, a.created_at, a.evidence::text as evidence,
                       t.amount, t.currency, t.direction, t.scenario, ac.iban
                from alerts a
                join transactions t on t.id = a.transaction_id
                join accounts ac on ac.id = t.account_id
                where a.status = ?
                order by a.created_at desc
                limit ?
                """,
                (rs, i) -> new AlertView(
                        rs.getString("id"), rs.getString("rule_code"), rs.getString("severity"),
                        rs.getString("status"), rs.getObject("created_at", OffsetDateTime.class),
                        rs.getString("iban"), rs.getBigDecimal("amount"), rs.getString("currency"),
                        rs.getString("direction"), rs.getString("scenario"), rs.getString("evidence")),
                status, safeLimit);
    }
}
