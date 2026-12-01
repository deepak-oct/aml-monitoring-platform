package com.deepak.aml.persistence;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.deepak.aml.domain.Direction;
import com.deepak.aml.domain.TransactionEvent;

@Repository
public class TransactionRepository {

    public record BandStats(int count, BigDecimal total) {
    }

    private final JdbcTemplate jdbc;

    public TransactionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UUID> findAccountId(String iban) {
        List<UUID> ids = jdbc.query("select id from accounts where iban = ?",
                (rs, i) -> rs.getObject("id", UUID.class), iban);
        return ids.stream().findFirst();
    }

    /** Returns false if this transaction id was already stored (duplicate delivery). */
    public boolean insertIfAbsent(UUID accountId, TransactionEvent e) {
        int rows = jdbc.update("""
                insert into transactions (id, account_id, counterparty_account, counterparty_country,
                                          amount, currency, direction, booked_at, scenario)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (id) do nothing
                """,
                e.id(), accountId, e.counterpartyAccount(), e.counterpartyCountry(), e.amount(),
                e.currency(), e.direction().name(), Timestamp.from(e.bookedAt()), e.scenario().name());
        return rows == 1;
    }

    public BandStats statsInBand(UUID accountId, Direction direction, BigDecimal minAmount,
            BigDecimal maxAmountExclusive, Instant from, Instant to) {
        return jdbc.queryForObject("""
                select count(*), coalesce(sum(amount), 0)
                from transactions
                where account_id = ? and direction = ?
                  and amount >= ? and amount < ?
                  and booked_at between ? and ?
                """,
                (rs, i) -> new BandStats(rs.getInt(1), rs.getBigDecimal(2)),
                accountId, direction.name(), minAmount, maxAmountExclusive,
                Timestamp.from(from), Timestamp.from(to));
    }

    public Optional<BigDecimal> findMatchingInflow(UUID accountId, Instant from, Instant to,
            BigDecimal minAmount, BigDecimal maxAmount) {
        List<BigDecimal> rows = jdbc.query("""
                select amount from transactions
                where account_id = ? and direction = 'IN'
                  and booked_at between ? and ?
                  and amount between ? and ?
                order by booked_at desc
                limit 1
                """,
                (rs, i) -> rs.getBigDecimal(1),
                accountId, Timestamp.from(from), Timestamp.from(to), minAmount, maxAmount);
        return rows.stream().findFirst();
    }
}
