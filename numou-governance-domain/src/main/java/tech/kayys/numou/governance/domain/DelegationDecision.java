package tech.kayys.numou.governance.domain;

import java.util.Objects;
import java.util.UUID;

/** Result of validating a delegated authority assignment and its complete chain. */
public record DelegationDecision(boolean valid, Reason reason, UUID rootAssignmentId, int chainDepth) {
    public DelegationDecision {
        Objects.requireNonNull(reason, "reason");
        if (chainDepth < 0) throw new IllegalArgumentException("chainDepth must not be negative");
    }
    public enum Reason {
        VALID, ASSIGNMENT_NOT_FOUND, DELEGATOR_NOT_FOUND, INACTIVE_DELEGATOR,
        FRAMEWORK_MISMATCH, DECISION_TYPE_MISMATCH, OUTCOME_ESCALATION,
        VALIDITY_ESCALATION, SELF_DELEGATION, CYCLE_DETECTED, MAX_DEPTH_EXCEEDED
    }
}
