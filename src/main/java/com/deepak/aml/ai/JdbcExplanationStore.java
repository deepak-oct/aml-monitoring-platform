package com.deepak.aml.ai;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcExplanationStore implements ExplanationStore {

    private final JdbcTemplate jdbc;

    public JdbcExplanationStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ExistingExplanation> findExisting(UUID alertId) {
        List<ExistingExplanation> rows = jdbc.query("""
                select explanation, explanation_status from alerts
                where id = ? and explanation is not null and explanation_status <> 'NONE'
                """,
                (rs, i) -> new ExistingExplanation(rs.getString(1), rs.getString(2)), alertId);
        return rows.stream().findFirst();
    }

    @Override
    @Transactional
    public void saveDraft(UUID alertId, String text, String provider, String model) {
        jdbc.update("""
                update alerts set explanation = ?, explanation_status = 'DRAFT', explanation_reviewed_at = null
                where id = ?
                """, text, alertId);
        jdbc.update("""
                insert into audit_log (event_type, entity_type, entity_id, payload)
                values ('EXPLANATION_GENERATED', 'ALERT', ?, jsonb_build_object('provider', ?::text, 'model', ?::text))
                """, alertId.toString(), provider, model);
    }

    @Override
    public void recordCall(AiCallRecord c) {
        jdbc.update("""
                insert into ai_call_log (alert_id, provider, model, status, system_prompt, user_prompt, response,
                                         guard_blocks, guard_warnings, latency_ms)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, c.alertId(), c.provider(), c.model(), c.status(), c.systemPrompt(), c.userPrompt(),
                c.response(), c.guardBlocks(), c.guardWarnings(), c.latencyMs());
    }

    @Override
    @Transactional
    public boolean review(UUID alertId, String decision) {
        int rows = jdbc.update("""
                update alerts set explanation_status = ?, explanation_reviewed_at = now()
                where id = ? and explanation_status = 'DRAFT'
                """, decision, alertId);
        if (rows == 0) {
            return false;
        }
        jdbc.update("""
                insert into audit_log (event_type, entity_type, entity_id, payload)
                values ('EXPLANATION_REVIEWED', 'ALERT', ?, jsonb_build_object('decision', ?::text))
                """, alertId.toString(), decision);
        return true;
    }
}
