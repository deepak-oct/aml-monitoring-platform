package com.deepak.aml.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * A small smoke test, not a quality benchmark. For a few alerts of each rule it generates an
 * explanation (without saving it) and measures: how often the output guard lets it through,
 * how often the text mentions at least one concept expected for that rule, and the latency.
 * The expected concepts come from the rule that raised the alert, i.e. the labelled ground truth.
 */
@Service
public class EvaluationService {

    public record RuleStats(int total, int ok, int blocked, int failed, int conceptHits) {
    }

    public record Report(int total, int ok, int blocked, int failed, int conceptHits, double avgLatencyMs,
            Map<String, RuleStats> byRule, String note) {
    }

    private static final Map<String, List<String>> EXPECTED = Map.of(
            "STRUCTURING", List.of("threshold", "just below", "just under", "band", "split", "repeated", "multiple", "similar"),
            "RAPID_MOVEMENT", List.of("incoming", "inflow", "outgoing", "outflow", "pass-through", "quickly", "minutes", "shortly"),
            "HIGH_RISK_COUNTRY", List.of("country", "jurisdiction", "higher-risk", "high-risk"),
            "LARGE_AMOUNT", List.of("large", "unusual", "amount", "size", "volume"));

    private final JdbcTemplate jdbc;
    private final ExplanationService explanations;

    public EvaluationService(JdbcTemplate jdbc, ExplanationService explanations) {
        this.jdbc = jdbc;
        this.explanations = explanations;
    }

    public Report run(int perRule) {
        int n = Math.max(1, Math.min(perRule, 10));
        Map<String, RuleStats> byRule = new LinkedHashMap<>();
        int total = 0, ok = 0, blocked = 0, failed = 0, hits = 0;
        long latencySum = 0;

        for (String rule : List.of("STRUCTURING", "RAPID_MOVEMENT", "HIGH_RISK_COUNTRY", "LARGE_AMOUNT")) {
            List<UUID> ids = jdbc.query(
                    "select id from alerts where rule_code = ? order by created_at desc limit ?",
                    (rs, i) -> rs.getObject(1, UUID.class), rule, n);
            int rt = 0, rok = 0, rblocked = 0, rfailed = 0, rhits = 0;
            for (UUID id : ids) {
                ExplanationResult r = explanations.generateWithoutSaving(id);
                rt++;
                latencySum += r.latencyMs();
                switch (r.status()) {
                    case "OK" -> {
                        rok++;
                        if (mentionsExpectedConcept(rule, r.explanation())) {
                            rhits++;
                        }
                    }
                    case "BLOCKED" -> rblocked++;
                    default -> rfailed++;
                }
            }
            byRule.put(rule, new RuleStats(rt, rok, rblocked, rfailed, rhits));
            total += rt;
            ok += rok;
            blocked += rblocked;
            failed += rfailed;
            hits += rhits;
        }
        return new Report(total, ok, blocked, failed, hits, total == 0 ? 0 : (double) latencySum / total, byRule,
                "Smoke test only: conceptHits counts explanations that mention at least one keyword expected for the rule.");
    }

    static boolean mentionsExpectedConcept(String rule, String text) {
        if (text == null) {
            return false;
        }
        String lower = text.toLowerCase();
        return EXPECTED.getOrDefault(rule, List.of()).stream().anyMatch(lower::contains);
    }
}
