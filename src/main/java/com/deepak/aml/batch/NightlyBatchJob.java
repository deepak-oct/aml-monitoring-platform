package com.deepak.aml.batch;

import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Runs the structuring back-fill, then the risk scoring, in ONE database transaction.
 * If anything fails, both steps roll back and the run is recorded as FAILED.
 *
 * Only one instance may run at a time, even with several application instances: the job
 * takes a PostgreSQL advisory lock for the duration of the transaction. An instance that
 * cannot get the lock records the run as SKIPPED and returns.
 */
@Component
public class NightlyBatchJob {

    static final String JOB_NAME = "NIGHTLY_RISK_BATCH";
    private static final long LOCK_KEY = 74_001L;

    private static final Logger log = LoggerFactory.getLogger(NightlyBatchJob.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final StructuringBackfill backfill;
    private final RiskScoring scoring;
    private final BatchProperties props;
    private final MeterRegistry metrics;

    public NightlyBatchJob(JdbcTemplate jdbc, TransactionTemplate tx, StructuringBackfill backfill,
            RiskScoring scoring, BatchProperties props, MeterRegistry metrics) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.backfill = backfill;
        this.scoring = scoring;
        this.props = props;
        this.metrics = metrics;
    }

    @Scheduled(cron = "${aml.batch.cron}", zone = "Europe/Stockholm")
    public void scheduledRun() {
        if (!props.enabled()) {
            return;
        }
        run();
    }

    public JobResult run() {
        // Recorded outside the main transaction, so a rollback cannot erase the run history
        Long runId = jdbc.queryForObject(
                "insert into job_runs (job_name, status) values (?, 'RUNNING') returning id",
                Long.class, JOB_NAME);
        long start = System.nanoTime();
        try {
            int[] counts = tx.execute(status -> {
                Boolean locked = jdbc.queryForObject("select pg_try_advisory_xact_lock(?)", Boolean.class, LOCK_KEY);
                if (!Boolean.TRUE.equals(locked)) {
                    return null;
                }
                return new int[] { backfill.run(), scoring.run() };
            });
            long ms = (System.nanoTime() - start) / 1_000_000;
            if (counts == null) {
                finish(runId, "SKIPPED", ms, null, null, "Another instance holds the lock");
                metrics.counter("aml.batch.runs", "status", "SKIPPED").increment();
                log.info("Nightly batch skipped: another instance is running");
                return new JobResult("SKIPPED", 0, 0, ms, null);
            }
            finish(runId, "SUCCESS", ms, counts[0], counts[1], null);
            metrics.counter("aml.batch.runs", "status", "SUCCESS").increment();
            metrics.timer("aml.batch.duration").record(ms, TimeUnit.MILLISECONDS);
            if (counts[0] > 0) {
                metrics.counter("aml.alerts.created", "rule", "STRUCTURING", "source", "batch")
                        .increment(counts[0]);
            }
            log.info("Nightly batch finished in {} ms: {} new structuring alerts, {} customer scores changed",
                    ms, counts[0], counts[1]);
            return new JobResult("SUCCESS", counts[0], counts[1], ms, null);
        } catch (RuntimeException e) {
            long ms = (System.nanoTime() - start) / 1_000_000;
            finish(runId, "FAILED", ms, null, null, e.toString());
            metrics.counter("aml.batch.runs", "status", "FAILED").increment();
            log.error("Nightly batch failed", e);
            return new JobResult("FAILED", 0, 0, ms, e.toString());
        }
    }

    private void finish(Long runId, String status, long ms, Integer alerts, Integer customers, String error) {
        jdbc.update("""
                update job_runs
                   set status = ?, finished_at = now(), duration_ms = ?,
                       alerts_created = ?, customers_scored = ?, error = ?
                 where id = ?
                """, status, ms, alerts, customers, error, runId);
    }
}
