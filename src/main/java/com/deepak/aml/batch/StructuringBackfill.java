package com.deepak.aml.batch;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Re-scans recent history for structuring patterns and creates the alerts that the
 * live rule could not raise yet (the first transfers of a pattern, or late arrivals).
 *
 * Uses the same band, window and minimum count as the live StructuringRule. The window
 * function counts, for every transfer in the band, the transfers of the same account
 * and direction within +/- the window. Safe to run twice: the unique constraint on
 * (transaction_id, rule_code) means existing alerts are skipped.
 */
@Component
public class StructuringBackfill {

    private static final String SQL = """
            with candidates as (
                select t.id,
                       t.booked_at,
                       count(*)      over w as cnt,
                       sum(t.amount) over w as total
                from transactions t
                where t.amount >= ? and t.amount < ?
                  and t.booked_at >= now() - make_interval(days => ?) - make_interval(hours => ?)
                window w as (
                    partition by t.account_id, t.direction
                    order by t.booked_at
                    range between make_interval(hours => ?) preceding
                              and make_interval(hours => ?) following
                )
            ),
            hits as (
                select id, cnt, total
                from candidates
                where cnt >= ?
                  and booked_at >= now() - make_interval(days => ?)
            ),
            created as (
                insert into alerts (transaction_id, rule_code, severity, evidence, detected_by)
                select id, 'STRUCTURING', 'HIGH',
                       jsonb_build_object('transfersInWindow', cnt,
                                          'totalAmount', total,
                                          'windowHours', ?::int,
                                          'band', ?::text || '-' || ?::text),
                       'BATCH'
                from hits
                on conflict (transaction_id, rule_code) do nothing
                returning id, evidence
            )
            insert into audit_log (event_type, entity_type, entity_id, payload)
            select 'ALERT_CREATED', 'ALERT', id::text, evidence from created
            """;

    private final JdbcTemplate jdbc;
    private final BatchProperties props;

    public StructuringBackfill(JdbcTemplate jdbc, BatchProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    /** Returns the number of new alerts. */
    public int run() {
        BatchProperties.Structuring s = props.structuring();
        return jdbc.update(SQL,
                s.bandLower(), s.bandUpper(),
                props.lookbackDays(), s.windowHours(),
                s.windowHours(), s.windowHours(),
                s.minCount(), props.lookbackDays(),
                s.windowHours(), s.bandLower(), s.bandUpper());
    }
}
