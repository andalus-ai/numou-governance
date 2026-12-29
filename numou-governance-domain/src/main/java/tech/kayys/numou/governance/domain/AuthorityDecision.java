package tech.kayys.numou.governance.domain;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Pure result of evaluating business authority; it is not a Security access decision. */
public record AuthorityDecision(boolean authorized, Reason reason, Set<String> permittedOutcomes,
                                UUID mandateId, UUID assignmentId) {
    public AuthorityDecision {
        Objects.requireNonNull(reason, "reason");
        permittedOutcomes = Set.copyOf(Objects.requireNonNull(permittedOutcomes, "permittedOutcomes"));
    }
    public enum Reason { AUTHORIZED, FRAMEWORK_INACTIVE, MANDATE_NOT_FOUND, MANDATE_INACTIVE,
        APPOINTMENT_REQUIRED, APPOINTMENT_INACTIVE, ASSIGNMENT_NOT_FOUND, ASSIGNMENT_INACTIVE,
        DECISION_TYPE_NOT_GRANTED, OUTCOME_NOT_GRANTED, DELEGATION_INVALID }
}
