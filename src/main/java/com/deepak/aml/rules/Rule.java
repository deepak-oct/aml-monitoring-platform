package com.deepak.aml.rules;

import java.util.Optional;
import java.util.UUID;

import com.deepak.aml.domain.TransactionEvent;

public interface Rule {

    /** Called after the transaction itself has been stored, so history queries can see it. */
    Optional<RuleHit> evaluate(TransactionEvent event, UUID accountId);
}
