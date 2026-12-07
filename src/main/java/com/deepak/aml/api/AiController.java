package com.deepak.aml.api;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.deepak.aml.ai.EvaluationService;
import com.deepak.aml.ai.ExplanationResult;
import com.deepak.aml.ai.ExplanationService;
import com.deepak.aml.ai.LlmClient;

@RestController
@RequestMapping("/api")
public class AiController {

    private final ExplanationService explanations;
    private final EvaluationService evaluation;
    private final LlmClient llm;

    public AiController(ExplanationService explanations, EvaluationService evaluation, LlmClient llm) {
        this.explanations = explanations;
        this.evaluation = evaluation;
        this.llm = llm;
    }

    @GetMapping("/ai/status")
    public Map<String, String> status() {
        return Map.of("provider", llm.provider(), "model", llm.model());
    }

    /** Creates (or returns the existing) draft explanation. Add ?force=true to regenerate. */
    @PostMapping("/alerts/{id}/explain")
    public ResponseEntity<ExplanationResult> explain(@PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean force) {
        ExplanationResult result = explanations.explain(id, force);
        HttpStatus http = "FAILED".equals(result.status()) ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.OK;
        return ResponseEntity.status(http).body(result);
    }

    /** A human analyst approves or rejects the AI draft: ?decision=APPROVED or REJECTED. */
    @PostMapping("/alerts/{id}/explanation/review")
    public ResponseEntity<Map<String, String>> review(@PathVariable UUID id, @RequestParam String decision) {
        try {
            boolean done = explanations.review(id, decision.toUpperCase());
            if (!done) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("error", "There is no draft explanation to review for this alert"));
            }
            return ResponseEntity.ok(Map.of("alertId", id.toString(), "explanationStatus", decision.toUpperCase()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Smoke test of the AI layer against labelled alerts. Calls the model several times. */
    @PostMapping("/ai/evaluate")
    public EvaluationService.Report evaluate(@RequestParam(defaultValue = "3") int perRule) {
        return evaluation.run(perRule);
    }
}
