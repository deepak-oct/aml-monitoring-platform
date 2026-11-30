package com.deepak.aml.seed;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.deepak.aml.generator.SyntheticAccount;
import com.deepak.aml.generator.SyntheticAccountPool;

/** On startup, inserts the synthetic customers and accounts if the table is empty. */
@Component
public class AccountSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountSeeder.class);

    private final JdbcTemplate jdbc;
    private final SyntheticAccountPool pool;

    public AccountSeeder(JdbcTemplate jdbc, SyntheticAccountPool pool) {
        this.jdbc = jdbc;
        this.pool = pool;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Integer existing = jdbc.queryForObject("select count(*) from accounts", Integer.class);
        if (existing != null && existing > 0) {
            return;
        }
        for (SyntheticAccount a : pool.accounts()) {
            UUID customerId = jdbc.queryForObject(
                    "insert into customers (name, country, risk_score) values (?, ?, 0) returning id",
                    UUID.class, a.ownerName(), a.country());
            jdbc.update("insert into accounts (customer_id, iban, currency) values (?, ?, ?)",
                    customerId, a.iban(), a.currency());
        }
        log.info("Seeded {} synthetic customers and accounts", pool.accounts().size());
    }
}
