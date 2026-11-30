package com.deepak.aml.domain;

/**
 * Ground-truth label attached to every synthetic transaction.
 * A real bank would not have this. We keep it so we can later measure how well
 * the rules engine and the AI explanations perform.
 */
public enum Scenario {
    NORMAL,
    STRUCTURING,        // many amounts just under a reporting threshold
    RAPID_MOVEMENT,     // money in, almost the same amount out within minutes
    HIGH_RISK_COUNTRY,  // counterparty in a high-risk jurisdiction
    VOLUME_SPIKE        // one amount far above the account's normal behaviour
}
