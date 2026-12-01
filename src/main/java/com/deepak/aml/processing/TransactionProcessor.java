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

@Service
public class TransactionProcessor {

    private static final Logger log = LoggerFactory.getLogger(TransactionProcessor.class);

    private final TransactionRepository transactions;
    private final AlertRepository alerts;
    private final List<Rule> rules;

    public TransactionProcessor(TransactionRepository transactions, AlertRepository alerts, List<Rule> rules) {
        this.transactions = transactions;
        this.alerts = alerts;
        this.rules = rules;
    }

    /**
     * Store the transaction, run every rule, store the alerts: all in one database
     * transaction. If anything fails, nothing is saved and Kafka redelivers the message.
     * Processing the same event twice does no harm (duplicate id is ignored).
     */
    @Transactional
    public void process(TransactionEvent event) {
        UUID accountId = transactions.findAccountId(event.accountIban())
                .orElseThrow(() -> new IllegalStateException("Unknown account " + event.accountIban()));

        if (!transactions.insertIfAbsent(accountId, event)) {
            log.debug("Duplicate transaction {} ignored", event.id());
            return;
        }

        for (Rule rule : rules) {
            rule.evaluate(event, accountId).ifPresent(hit -> {
                alerts.insertIfAbsent(event.id(), hit);
                log.info("Alert {} on transaction {}", hit.ruleCode(), event.id());
            });
        }
    }
}
