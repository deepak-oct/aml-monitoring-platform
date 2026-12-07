package com.deepak.aml.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Checks what the model wrote before anyone sees it.
 * BLOCKS (the text is discarded): empty or very long output, leaked personal data, accusations,
 * and recommendations to take a decision (the model may only explain).
 * WARNS (the text is kept but flagged): numbers that do not appear in the alert facts.
 */
@Component
public class OutputGuard {

    public record GuardResult(List<String> blocks, List<String> warnings) {
        public boolean allowed() {
            return blocks.isEmpty();
        }
    }

    private static final int MAX_CHARS = 2500;
    private static final int WARN_CHARS = 1200;

    private static final List<Pattern> FORBIDDEN = List.of(
            Pattern.compile("\\b(is|are|was|were)\\s+(guilty|a\\s+criminal|criminals?)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(confirmed|proven|definitely|clearly)\\s+(money[- ]launder\\w*|launder\\w*|fraud\\w*|criminal\\w*)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(freeze|block|close|terminate|suspend)\\s+(the|this|their|his|her)\\s+(account|customer|alert)\\b",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(dismiss|clear)\\s+(the|this)\\s+alert\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(must|should)\\s+(immediately\\s+)?(file|submit)\\s+(a|an|the)\\s+(sar|str|report)\\b",
                    Pattern.CASE_INSENSITIVE));

    private static final Pattern NUMBER = Pattern.compile("\\d[\\d,]*(?:\\.\\d+)?");

    private final PiiMasker masker;

    public OutputGuard(PiiMasker masker) {
        this.masker = masker;
    }

    /** @param factsText the prompt that was sent; numbers in the answer should come from it */
    public GuardResult check(String response, String factsText) {
        List<String> blocks = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (response == null || response.isBlank()) {
            blocks.add("Empty response");
            return new GuardResult(blocks, warnings);
        }
        if (response.length() > MAX_CHARS) {
            blocks.add("Response too long (" + response.length() + " characters)");
        } else if (response.length() > WARN_CHARS) {
            warnings.add("Response longer than requested (" + response.length() + " characters)");
        }
        if (masker.containsPii(response)) {
            blocks.add("Response contains personal data (account number, e-mail or phone)");
        }
        for (Pattern p : FORBIDDEN) {
            Matcher m = p.matcher(response);
            if (m.find()) {
                blocks.add("Response contains a conclusion or decision recommendation: \"" + m.group() + "\"");
            }
        }

        Set<String> known = numbersIn(factsText);
        Set<String> unknown = new LinkedHashSet<>();
        for (String n : numbersIn(response)) {
            if (!known.contains(n)) {
                unknown.add(n);
            }
        }
        if (!unknown.isEmpty()) {
            warnings.add("Numbers not found in the alert facts: " + unknown);
        }
        return new GuardResult(blocks, warnings);
    }

    /** Numbers with at least three digits, normalised so "9,500.00" and "9500" compare equal. */
    static Set<String> numbersIn(String text) {
        Set<String> out = new LinkedHashSet<>();
        if (text == null) {
            return out;
        }
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            String n = normalise(m.group());
            if (n.replace(".", "").length() >= 3) {
                out.add(n);
            }
        }
        return out;
    }

    static String normalise(String raw) {
        String s = raw.replace(",", "");
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) {
                s = s.substring(0, s.length() - 1);
            }
        }
        return s;
    }
}
