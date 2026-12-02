package com.deepak.aml.api;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.deepak.aml.batch.JobResult;
import com.deepak.aml.batch.NightlyBatchJob;

@RestController
@RequestMapping("/api")
public class BatchController {

    public record JobRunView(long id, String jobName, String status, OffsetDateTime startedAt,
            Long durationMs, Integer alertsCreated, Integer customersScored, String error) {
    }

    public record CustomerRiskView(String customerId, String name, int riskScore, OffsetDateTime riskUpdatedAt) {
    }

    private final NightlyBatchJob job;
    private final JdbcTemplate jdbc;

    public BatchController(NightlyBatchJob job, JdbcTemplate jdbc) {
        this.job = job;
        this.jdbc = jdbc;
    }

    /** Runs the nightly job now (for demos and testing). Safe to call repeatedly. */
    @PostMapping("/batch/run")
    public JobResult runNow() {
        return job.run();
    }

    @GetMapping("/batch/runs")
    public List<JobRunView> runs(@RequestParam(defaultValue = "10") int limit) {
        return jdbc.query("""
                select id, job_name, status, started_at, duration_ms, alerts_created, customers_scored, error
                from job_runs order by started_at desc limit ?
                """,
                (rs, i) -> new JobRunView(rs.getLong("id"), rs.getString("job_name"), rs.getString("status"),
                        rs.getObject("started_at", OffsetDateTime.class), (Long) rs.getObject("duration_ms"),
                        (Integer) rs.getObject("alerts_created"), (Integer) rs.getObject("customers_scored"),
                        rs.getString("error")),
                Math.max(1, Math.min(limit, 100)));
    }

    @GetMapping("/customers/risk")
    public List<CustomerRiskView> topRisk(@RequestParam(defaultValue = "10") int limit) {
        return jdbc.query("""
                select id, name, risk_score, risk_updated_at
                from customers where risk_score > 0
                order by risk_score desc, name limit ?
                """,
                (rs, i) -> new CustomerRiskView(rs.getString("id"), rs.getString("name"), rs.getInt("risk_score"),
                        rs.getObject("risk_updated_at", OffsetDateTime.class)),
                Math.max(1, Math.min(limit, 200)));
    }
}
