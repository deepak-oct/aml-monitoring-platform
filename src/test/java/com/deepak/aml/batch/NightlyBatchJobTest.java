package com.deepak.aml.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.deepak.aml.AbstractIntegrationTest;

class NightlyBatchJobTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    NightlyBatchJob job;

    private UUID newAccount() {
        UUID customer = jdbc.queryForObject(
                "insert into customers (name, country) values ('Batch Test', 'SE') returning id", UUID.class);
        return jdbc.queryForObject(
                "insert into accounts (customer_id, iban, currency) values (?, ?, 'SEK') returning id",
                UUID.class, customer, "SE" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
    }

    private void insertTx(UUID account, String amount, Instant bookedAt) {
        jdbc.update("""
                insert into transactions (account_id, counterparty_account, counterparty_country, amount,
                                          currency, direction, booked_at, scenario)
                values (?, 'DE0000000000', 'DE', cast(? as numeric), 'SEK', 'OUT', ?, 'STRUCTURING')
                """, account, amount, Timestamp.from(bookedAt));
    }

    @Test
    void backfillFindsStructuringThatLiveRulesMissed_andIsSafeToRunTwice() {
        UUID account = newAccount();
        // 8 transfers just under 10,000 within a few hours, inserted directly (no live rule ran)
        for (int i = 0; i < 8; i++) {
            insertTx(account, "9500.00", Instant.now().minus(i * 20L, ChronoUnit.MINUTES));
        }
        // plus one normal payment and one just outside the band that must not be flagged
        insertTx(account, "250.00", Instant.now().minus(30, ChronoUnit.MINUTES));
        insertTx(account, "10000.00", Instant.now().minus(40, ChronoUnit.MINUTES));

        JobResult first = job.run();
        assertEquals("SUCCESS", first.status());
        assertTrue(first.alertsCreated() >= 8);

        Integer batchAlerts = jdbc.queryForObject("""
                select count(*) from alerts a join transactions t on t.id = a.transaction_id
                where t.account_id = ? and a.rule_code = 'STRUCTURING' and a.detected_by = 'BATCH'
                """, Integer.class, account);
        assertEquals(8, batchAlerts);

        // second run changes nothing
        JobResult second = job.run();
        assertEquals("SUCCESS", second.status());
        Integer after = jdbc.queryForObject("""
                select count(*) from alerts a join transactions t on t.id = a.transaction_id
                where t.account_id = ?
                """, Integer.class, account);
        assertEquals(8, after);
    }

    @Test
    void riskScoreIsCappedAndStableAcrossRuns() {
        UUID account = newAccount();
        for (int i = 0; i < 8; i++) {
            insertTx(account, "9600.00", Instant.now().minus(i * 15L, ChronoUnit.MINUTES));
        }
        job.run();
        UUID customer = jdbc.queryForObject("select customer_id from accounts where id = ?", UUID.class, account);

        // 8 HIGH alerts x 20 = 160, capped at 100
        Integer score = jdbc.queryForObject("select risk_score from customers where id = ?", Integer.class, customer);
        assertEquals(100, score);

        job.run();
        Integer again = jdbc.queryForObject("select risk_score from customers where id = ?", Integer.class, customer);
        assertEquals(100, again);
    }

    @Test
    void everyRunIsRecordedInJobRuns() {
        job.run();
        Integer n = jdbc.queryForObject(
                "select count(*) from job_runs where job_name = 'NIGHTLY_RISK_BATCH' and status = 'SUCCESS'",
                Integer.class);
        assertTrue(n >= 1);
    }
}
