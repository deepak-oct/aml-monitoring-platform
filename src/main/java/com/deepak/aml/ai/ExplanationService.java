package com.deepak.aml.ai;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.deepak.aml.ai.ExplanationStore.AiCallRecord;
import com.deepak.aml.ai.ExplanationStore.ExistingExplanation;
import com.deepak.aml.ai.LlmClient.LlmResponse;
import com.deepak.aml.ai.OutputGuard.GuardResult;
import com.deepak.aml.ai.PromptBuilder.Prompt;

/**
 * Explains an alert in plain language. The model can only explain: it never changes an alert's
 * status, and what it writes is a DRAFT until a human approves it. This service is not part of
 * the Kafka path, so a slow or unavailable model can never delay or lose an alert.
 */
@Service
public class ExplanationService {

    private final AlertContextSource source;
    private final ExplanationStore store;
    private final LlmClient llm;
    private final PromptBuilder builder;
    private final TypologyRetriever retriever;
    private final PiiMasker masker;
    private final OutputGuard guard;

    public ExplanationService(AlertContextSource source, ExplanationStore store, LlmClient llm,
            PromptBuilder builder, TypologyRetriever retriever, PiiMasker masker, OutputGuard guard) {
        this.source = source;
        this.store = store;
        this.llm = llm;
        this.builder = builder;
        this.retriever = retriever;
        this.masker = masker;
        this.guard = guard;
    }

    public ExplanationResult explain(UUID alertId, boolean force) {
        AlertContext ctx = source.load(alertId).orElseThrow(() -> new AlertNotFoundException(alertId));

        if (!force) {
            Optional<ExistingExplanation> existing = store.findExisting(alertId);
            if (existing.isPresent()) {
                return new ExplanationResult(alertId, existing.get().status(), existing.get().text(),
                        llm.provider(), llm.model(), List.of(), List.of(), true, 0);
            }
        }

        ExplanationResult result = generate(ctx);
        if ("OK".equals(result.status())) {
            store.saveDraft(alertId, result.explanation(), result.provider(), result.model());
            return result.withStatus("DRAFT");
        }
        return result;
    }

    /** Generates and logs an explanation without saving it on the alert (used by the evaluation). */
    public ExplanationResult generateWithoutSaving(UUID alertId) {
        AlertContext ctx = source.load(alertId).orElseThrow(() -> new AlertNotFoundException(alertId));
        return generate(ctx);
    }

    /** @param decision APPROVED or REJECTED */
    public boolean review(UUID alertId, String decision) {
        if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new IllegalArgumentException("decision must be APPROVED or REJECTED");
        }
        return store.review(alertId, decision);
    }

    private ExplanationResult generate(AlertContext ctx) {
        String notes = retriever.notesFor(ctx.ruleCode());
        Prompt prompt = builder.build(ctx, notes);
        String system = prompt.system();
        String user = masker.scrub(prompt.user());

        long start = System.nanoTime();
        LlmResponse response;
        try {
            response = llm.complete(system, user);
        } catch (LlmUnavailableException e) {
            long ms = elapsedMs(start);
            store.recordCall(new AiCallRecord(ctx.alertId(), llm.provider(), llm.model(), "FAILED", system, user,
                    null, e.getMessage(), null, ms));
            return new ExplanationResult(ctx.alertId(), "FAILED", null, llm.provider(), llm.model(),
                    List.of(e.getMessage()), List.of(), false, ms);
        }
        long ms = elapsedMs(start);

        GuardResult verdict = guard.check(response.text(), user);
        String status = verdict.allowed() ? "OK" : "BLOCKED";
        store.recordCall(new AiCallRecord(ctx.alertId(), llm.provider(), response.model(), status, system, user,
                response.text(), String.join(" | ", verdict.blocks()), String.join(" | ", verdict.warnings()), ms));

        return new ExplanationResult(ctx.alertId(), status, verdict.allowed() ? response.text().trim() : null,
                llm.provider(), response.model(), verdict.blocks(), verdict.warnings(), false, ms);
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
