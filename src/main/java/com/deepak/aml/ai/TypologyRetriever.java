package com.deepak.aml.ai;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Looks up the background note for a rule (src/main/resources/typologies/RULE_CODE.md).
 * This is simple rule-keyed retrieval, not vector search. The interface is small on purpose:
 * it can later be replaced by an embedding-based retriever without touching the rest.
 */
@Component
public class TypologyRetriever {

    private static final Pattern SAFE_CODE = Pattern.compile("[A-Z_]{1,40}");

    public String notesFor(String ruleCode) {
        if (ruleCode == null || !SAFE_CODE.matcher(ruleCode).matches()) {
            return "";
        }
        try (InputStream in = TypologyRetriever.class.getResourceAsStream("/typologies/" + ruleCode + ".md")) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return "";
        }
    }
}
