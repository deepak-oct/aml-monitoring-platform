package com.deepak.aml.batch;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Recomputes every customer's risk score from scratch: the weighted sum of their open
 * alerts in the last N days, capped at 100. Because the score is calculated from the data
 * and never incremented, running the job twice gives the same result. Only rows whose score
 * actually changed are written.
 */
@Component
public class RiskScoring {

    private static final String SQL = """
            with scores as (
                select ac.customer_id,
                       least(100, sum(case a.severity
                                          when 'HIGH'   then ?::int
                                          when 'MEDIUM' then ?::int
                                          else ?::int end))::int as score
                from alerts a
                join transactions t on t.id = a.transaction_id
                join accounts ac    on ac.id = t.account_id
                where a.status = 'OPEN'
                  and a.created_at >= now() - make_interval(days => ?)
                group by ac.customer_id
            )
            update customers c
               set risk_score = coalesce(s.score, 0),
                   risk_updated_at = now()
              from customers base
              left join scores s on s.customer_id = base.id
             where c.id = base.id
               and c.risk_score is distinct from coalesce(s.score, 0)
            """;

    private final JdbcTemplate jdbc;
    private final BatchProperties props;

    public RiskScoring(JdbcTemplate jdbc, BatchProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    /** Returns the number of customers whose score changed. */
    public int run() {
        return jdbc.update(SQL, props.weightHigh(), props.weightMedium(), props.weightLow(),
                props.riskWindowDays());
    }
}
