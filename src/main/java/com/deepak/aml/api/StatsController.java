package com.deepak.aml.api;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class StatsController {

    public record Stats(long transactions, long alerts, long openAlerts, Map<String, Long> alertsByRule) {
    }

    private final JdbcTemplate jdbc;

    public StatsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Row counts straight from the database. The load-test script uses this to know when the consumer has caught up. */
    @GetMapping("/stats")
    public Stats stats() {
        long tx = count("select count(*) from transactions");
        long alerts = count("select count(*) from alerts");
        long open = count("select count(*) from alerts where status = 'OPEN'");
        Map<String, Long> byRule = new LinkedHashMap<>();
        jdbc.query("select rule_code, count(*) from alerts group by rule_code order by rule_code",
                rs -> {
                    byRule.put(rs.getString(1), rs.getLong(2));
                });
        return new Stats(tx, alerts, open, byRule);
    }

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n == null ? 0 : n;
    }
}
