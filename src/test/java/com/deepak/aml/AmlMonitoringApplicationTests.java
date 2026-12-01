package com.deepak.aml;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class AmlMonitoringApplicationTests extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void contextLoadsAndMigrationsRun() {
        // Passes if Spring starts and Flyway applies all migrations
    }

    @Test
    void syntheticAccountsAreSeeded() {
        Integer count = jdbc.queryForObject("select count(*) from accounts", Integer.class);
        assertEquals(50, count);
    }
}
