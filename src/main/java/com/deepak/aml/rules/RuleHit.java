package com.deepak.aml.rules;

import java.util.Map;

/** Result of a rule that fired: which rule, how serious, and the evidence behind it. */
public record RuleHit(String ruleCode, Severity severity, Map<String, Object> evidence) {
}
