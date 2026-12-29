package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Deterministic domain policy for evaluating a single actor's decision authority. */
public final class AuthorityEvaluator {
    private final DelegationValidator delegationValidator;

    public AuthorityEvaluator() { this(new DelegationValidator()); }

    public AuthorityEvaluator(DelegationValidator delegationValidator) {
        this.delegationValidator = Objects.requireNonNull(delegationValidator, "delegationValidator");
    }

    public AuthorityDecision evaluate(GovernanceFramework framework, Mandate mandate,
                                      Appointment appointment, List<AuthorityAssignment> assignments,
                                      ActorRef actor, String decisionType, String requestedOutcome,
                                      Instant at) {
        Objects.requireNonNull(assignments, "assignments");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(decisionType, "decisionType");
        Objects.requireNonNull(requestedOutcome, "requestedOutcome");
        Objects.requireNonNull(at, "at");
        if (framework == null || !framework.active())
            return deny(AuthorityDecision.Reason.FRAMEWORK_INACTIVE);
        if (mandate == null) return deny(AuthorityDecision.Reason.MANDATE_NOT_FOUND);
        if (!mandate.frameworkId().equals(framework.id()) || !mandate.effectiveAt(at))
            return deny(AuthorityDecision.Reason.MANDATE_INACTIVE);
        if (!mandate.decisionType().equals(decisionType))
            return deny(AuthorityDecision.Reason.DECISION_TYPE_NOT_GRANTED);
        if (!mandate.allowedOutcomes().contains(requestedOutcome))
            return deny(AuthorityDecision.Reason.OUTCOME_NOT_GRANTED);

        for (AuthorityAssignment assignment : assignments) {
            if (!assignment.holder().equals(actor) || !assignment.frameworkId().equals(framework.id())
                    || !assignment.effectiveAt(at) || !assignment.decisionType().equals(decisionType)
                    || !assignment.allowedOutcomes().contains(requestedOutcome)) continue;

            if (assignment.delegatedFromAssignmentId() == null) {
                if (appointment == null) return deny(AuthorityDecision.Reason.APPOINTMENT_REQUIRED);
                if (!appointment.bodyId().equals(mandate.bodyId())
                        || !appointment.appointee().equals(actor) || !appointment.effectiveAt(at))
                    return deny(AuthorityDecision.Reason.APPOINTMENT_INACTIVE);
            } else {
                var delegation = delegationValidator.validate(assignment, assignments, at);
                if (!delegation.valid()) return deny(AuthorityDecision.Reason.DELEGATION_INVALID);
            }
            return new AuthorityDecision(true, AuthorityDecision.Reason.AUTHORIZED,
                    assignment.allowedOutcomes(), mandate.id(), assignment.id());
        }
        return deny(AuthorityDecision.Reason.ASSIGNMENT_NOT_FOUND);
    }

    private static AuthorityDecision deny(AuthorityDecision.Reason reason) {
        return new AuthorityDecision(false, reason, java.util.Set.of(), null, null);
    }
}
