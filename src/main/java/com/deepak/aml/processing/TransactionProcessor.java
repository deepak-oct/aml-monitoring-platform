package com.deepak.aml.processing;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepak.aml.domain.TransactionEvent;
import com.deepak.aml.persistence.AlertRepository;
import com.deepak.aml.persistence.TransactionRepository;
import com.deepak.aml.rules.Rule;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@Service
public class TransactionProcessor {

    private static final Logger log = LoggerFactory.getLogger(TransactionProcessor.class);

    private final TransactionRepository transactions;
    private final AlertRepository alerts;
    private final List<Rule> rules;
    private final MeterRegistry metrics;
    private final Timer processingTimer;

    public TransactionProcessor(TransactionRepository transactions, AlertRepository alerts, List<Rule> rules,
            MeterRegistry metrics) {
        this.transactions = transactions;
        this.alerts = alerts;
        this.rules = rules;
        this.metrics = metrics;
        // Histogram buckets let Prometheus/Grafana compute p50/p95/p99
        this.processingTimer = Timer.builder("aml.transaction.processing")
                .description("Time to store one transaction, run the rules and store the alerts")
                .publishPercentileHistogram()
                .register(metrics);
    }

    /**
     * Store the transaction, run every rule, store the alerts: all in one database
     * transaction. If anything fails, nothing is saved and Kafka redelivers the message.
     * Processing the same event twice does no harm (duplicate id is ignored).
     *
     * Metrics: the timer covers the work inside this method (not the final commit). A retried
     * message is counted once per attempt.
     */
    @Transactional
    public void process(TransactionEvent event) {
        Timer.Sample sample = Timer.start(metrics);
        try {
            boolean stored = doProcess(event);
            metrics.counter("aml.transactions.processed", "result", stored ? "stored" : "duplicate").increment();
        } catch (RuntimeException e) {
            metrics.counter("aml.transactions.processed", "result", "failed").increment();
            throw e;
        } finally {
            sample.stop(processingTimer);
        }
    }

    private boolean doProcess(TransactionEvent event) {
        UUID accountId = transactions.findAccountId(event.accountIban())
                .orElseThrow(() -> new IllegalStateException("Unknown account " + event.accountIban()));

        if (!transactions.insertIfAbsent(accountId, event)) {
            log.debug("Duplicate transaction {} ignored", event.id());
            return false;
        }

        for (Rule rule : rules) {
            rule.evaluate(event, accountId).ifPresent(hit -> {
                alerts.insertIfAbsent(event.id(), hit).ifPresent(id -> {
                    metrics.counter("aml.alerts.created", "rule", hit.ruleCode(), "source", "stream").increment();
                    log.info("Alert {} on transaction {}", hit.ruleCode(), event.id());
                });
            });
        }
        return true;
    }
}
