package com.deepak.aml.ai;

import java.util.Optional;
import java.util.UUID;

public interface ExplanationStore {

    record ExistingExplanation(String text, String status) {
    }

    record AiCallRecord(UUID alertId, String provider, String model, String status, String systemPrompt,
            String userPrompt, String response, String guardBlocks, String guardWarnings, long latencyMs) {
    }

    Optional<ExistingExplanation> findExisting(UUID alertId);

    /** Saves the text as a DRAFT and writes an audit entry. */
    void saveDraft(UUID alertId, String text, String provider, String model);

    void recordCall(AiCallRecord call);

    /** Only a DRAFT can be reviewed. Returns false if the alert has no draft. */
    boolean review(UUID alertId, String decision);
}
