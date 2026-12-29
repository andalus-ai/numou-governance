package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Validates delegation as a non-escalating chain rooted in a direct authority grant. */
public final class DelegationValidator {
    private final int maximumDepth;

    public DelegationValidator() { this(16); }

    public DelegationValidator(int maximumDepth) {
        if (maximumDepth < 1) throw new IllegalArgumentException("maximumDepth must be positive");
        this.maximumDepth = maximumDepth;
    }

    public DelegationDecision validate(AuthorityAssignment assignment,
                                       List<AuthorityAssignment> assignments,
                                       Instant at) {
        Objects.requireNonNull(assignments, "assignments");
        Objects.requireNonNull(at, "at");
        if (assignment == null) return invalid(DelegationDecision.Reason.ASSIGNMENT_NOT_FOUND, 0);
        var byId = assignments.stream().collect(java.util.stream.Collectors.toMap(
                AuthorityAssignment::id, a -> a, (left, right) -> left));
        byId.putIfAbsent(assignment.id(), assignment);
        var visited = new HashSet<UUID>();
        var current = assignment;
        int depth = 0;
        while (current.delegatedFromAssignmentId() != null) {
            if (depth >= maximumDepth)
                return invalid(DelegationDecision.Reason.MAX_DEPTH_EXCEEDED, depth);
            if (!visited.add(current.id()))
                return invalid(DelegationDecision.Reason.CYCLE_DETECTED, depth);
            var parent = byId.get(current.delegatedFromAssignmentId());
            if (parent == null)
                return invalid(DelegationDecision.Reason.DELEGATOR_NOT_FOUND, depth);
            if (parent.id().equals(current.id()) || parent.holder().equals(current.holder()))
                return invalid(DelegationDecision.Reason.SELF_DELEGATION, depth);
            if (!parent.active() || !parent.effectiveAt(at))
                return invalid(DelegationDecision.Reason.INACTIVE_DELEGATOR, depth);
            if (!parent.frameworkId().equals(current.frameworkId()))
                return invalid(DelegationDecision.Reason.FRAMEWORK_MISMATCH, depth);
            if (!parent.decisionType().equals(current.decisionType()))
                return invalid(DelegationDecision.Reason.DECISION_TYPE_MISMATCH, depth);
            if (!parent.allowedOutcomes().containsAll(current.allowedOutcomes()))
                return invalid(DelegationDecision.Reason.OUTCOME_ESCALATION, depth);
            if (current.validFrom().isBefore(parent.validFrom())
                    || (parent.validUntil() != null && (current.validUntil() == null
                    || current.validUntil().isAfter(parent.validUntil()))))
                return invalid(DelegationDecision.Reason.VALIDITY_ESCALATION, depth);
            current = parent;
            depth++;
        }
        if (!current.effectiveAt(at))
            return invalid(DelegationDecision.Reason.INACTIVE_DELEGATOR, depth);
        return new DelegationDecision(true, DelegationDecision.Reason.VALID, current.id(), depth);
    }

    private static DelegationDecision invalid(DelegationDecision.Reason reason, int depth) {
        return new DelegationDecision(false, reason, null, depth);
    }
}
