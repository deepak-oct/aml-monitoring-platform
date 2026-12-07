package com.deepak.aml.ai;

import java.util.List;
import java.util.UUID;

/**
 * status: DRAFT (generated and saved, waiting for a human), APPROVED / REJECTED (a cached,
 * already reviewed explanation), OK (generated but not saved, used by the evaluation),
 * BLOCKED (the output guard refused it) or FAILED (the model could not be reached).
 */
public record ExplanationResult(UUID alertId, String status, String explanation, String provider, String model,
        List<String> problems, List<String> warnings, boolean cached, long latencyMs) {

    public ExplanationResult withStatus(String newStatus) {
        return new ExplanationResult(alertId, newStatus, explanation, provider, model, problems, warnings, cached,
                latencyMs);
    }
}
