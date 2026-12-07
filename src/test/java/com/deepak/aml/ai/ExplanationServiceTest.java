package com.deepak.aml.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ExplanationServiceTest {

    // ---- hand-written fakes (no mocking library needed) ----

    static class FakeLlm implements LlmClient {
        String reply = "";
        boolean down;
        int calls;
        String lastUserPrompt;

        public String provider() {
            return "fake";
        }

        public String model() {
            return "fake-model";
        }

        public LlmResponse complete(String system, String user) {
            calls++;
            lastUserPrompt = user;
            if (down) {
                throw new LlmUnavailableException("connection refused");
            }
            return new LlmResponse(reply, "fake-model");
        }
    }

    static class FakeStore implements ExplanationStore {
        Optional<ExistingExplanation> existing = Optional.empty();
        final List<AiCallRecord> calls = new ArrayList<>();
        String savedText;
        String reviewed;
        boolean hasDraft = true;

        public Optional<ExistingExplanation> findExisting(UUID id) {
            return existing;
        }

        public void saveDraft(UUID id, String text, String provider, String model) {
            savedText = text;
        }

        public void recordCall(AiCallRecord c) {
            calls.add(c);
        }

        public boolean review(UUID id, String decision) {
            if (!hasDraft) {
                return false;
            }
            reviewed = decision;
            return true;
        }
    }

    private final UUID alertId = UUID.randomUUID();
    private final FakeLlm llm = new FakeLlm();
    private final FakeStore store = new FakeStore();
    private boolean alertExists = true;

    private ExplanationService service() {
        AlertContextSource source = id -> alertExists
                ? Optional.of(PromptBuilderTest.sample(Map.of("transfersInWindow", 8, "band", "9000-10000")))
                : Optional.empty();
        PiiMasker masker = new PiiMasker();
        return new ExplanationService(source, store, llm, new PromptBuilder(masker), new TypologyRetriever(),
                masker, new OutputGuard(masker));
    }

    private static final String GOOD = "What was flagged\nEight transfers of 9,500 SEK near the 10,000 band.\n"
            + "Why it may matter\nCould indicate structuring, but there may be innocent explanations.\n"
            + "Suggested checks for the analyst\nCompare with the usual pattern.";

    @Test
    void goodAnswerIsSavedAsDraftAndLogged() {
        llm.reply = GOOD;
        ExplanationResult r = service().explain(alertId, false);
        assertEquals("DRAFT", r.status());
        assertEquals(GOOD, store.savedText);
        assertEquals(1, store.calls.size());
        assertEquals("OK", store.calls.get(0).status());
    }

    @Test
    void promptSentToTheModelIsMasked() {
        llm.reply = GOOD;
        service().explain(alertId, false);
        assertFalse(llm.lastUserPrompt.contains("SE4512345678901234"));
        assertTrue(llm.lastUserPrompt.contains("SE****1234"));
        // the typology note for the rule is included
        assertTrue(llm.lastUserPrompt.contains("Structuring"));
    }

    @Test
    void blockedAnswerIsNotSavedButIsLogged() {
        llm.reply = "You should freeze the account immediately.";
        ExplanationResult r = service().explain(alertId, false);
        assertEquals("BLOCKED", r.status());
        assertEquals(null, r.explanation());
        assertEquals(null, store.savedText);
        assertEquals("BLOCKED", store.calls.get(0).status());
        assertTrue(store.calls.get(0).response().contains("freeze"));
    }

    @Test
    void unavailableModelGivesFailedAndNothingIsSaved() {
        llm.down = true;
        ExplanationResult r = service().explain(alertId, false);
        assertEquals("FAILED", r.status());
        assertEquals(null, store.savedText);
        assertEquals("FAILED", store.calls.get(0).status());
    }

    @Test
    void existingExplanationIsReturnedWithoutCallingTheModel() {
        store.existing = Optional.of(new ExplanationStore.ExistingExplanation("old text", "APPROVED"));
        ExplanationResult r = service().explain(alertId, false);
        assertTrue(r.cached());
        assertEquals("APPROVED", r.status());
        assertEquals(0, llm.calls);
    }

    @Test
    void forceRegeneratesEvenWhenAnExplanationExists() {
        store.existing = Optional.of(new ExplanationStore.ExistingExplanation("old text", "DRAFT"));
        llm.reply = GOOD;
        ExplanationResult r = service().explain(alertId, true);
        assertEquals("DRAFT", r.status());
        assertEquals(1, llm.calls);
    }

    @Test
    void unknownAlertThrowsNotFound() {
        alertExists = false;
        assertThrows(AlertNotFoundException.class, () -> service().explain(alertId, false));
    }

    @Test
    void reviewAcceptsOnlyApprovedOrRejected() {
        assertTrue(service().review(alertId, "APPROVED"));
        assertEquals("APPROVED", store.reviewed);
        assertThrows(IllegalArgumentException.class, () -> service().review(alertId, "CLOSE_ALERT"));
        store.hasDraft = false;
        assertFalse(service().review(alertId, "REJECTED"));
    }

    @Test
    void generateWithoutSavingNeverTouchesTheAlert() {
        llm.reply = GOOD;
        ExplanationResult r = service().generateWithoutSaving(alertId);
        assertEquals("OK", r.status());
        assertEquals(null, store.savedText);
        assertEquals(1, store.calls.size());
    }
}
