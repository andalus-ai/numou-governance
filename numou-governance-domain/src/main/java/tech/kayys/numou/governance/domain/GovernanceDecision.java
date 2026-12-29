package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable recorded governance outcome. Corrections and appeals supersede; they never mutate it. */
public record GovernanceDecision(UUID id, UUID caseId, UUID frameworkId, UUID mandateId,
                                 Nature nature, DecisionEvaluation.Result result,
                                 String outcomeCode, String rationale, Instant decidedAt,
                                 int revision, UUID supersedesDecisionId, String supersessionReason) {
    public GovernanceDecision {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(mandateId, "mandateId");
        Objects.requireNonNull(nature, "nature");
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(outcomeCode, "outcomeCode");
        Objects.requireNonNull(rationale, "rationale");
        Objects.requireNonNull(decidedAt, "decidedAt");
        if (outcomeCode.isBlank() || rationale.isBlank()) throw new IllegalArgumentException("outcome and rationale are required");
        if (revision < 1) throw new IllegalArgumentException("revision must be positive");
        if ((supersedesDecisionId == null) != (supersessionReason == null))
            throw new IllegalArgumentException("superseded decision and reason must be supplied together");
        if (supersessionReason != null && supersessionReason.isBlank())
            throw new IllegalArgumentException("supersession reason must not be blank");
        if (id.equals(supersedesDecisionId)) throw new IllegalArgumentException("decision cannot supersede itself");
    }
    public enum Nature { OPINION, RECOMMENDATION, APPROVAL, REJECTION, BINDING_RESOLUTION }
}