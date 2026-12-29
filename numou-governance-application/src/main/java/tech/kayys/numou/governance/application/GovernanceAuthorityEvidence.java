package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ActorRef;
import tech.kayys.numou.governance.domain.AuthorityDecision;
import java.util.Objects;
import java.util.UUID;

/** Authority result bound to the trusted actor, framework, decision type and requested outcome. */
public record GovernanceAuthorityEvidence(ActorRef actor, UUID frameworkId, UUID mandateId,
                                          String decisionType, String outcomeCode,
                                          AuthorityDecision decision) {
    public GovernanceAuthorityEvidence {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(mandateId, "mandateId");
        Objects.requireNonNull(decisionType, "decisionType");
        Objects.requireNonNull(outcomeCode, "outcomeCode");
        Objects.requireNonNull(decision, "decision");
        if (decisionType.isBlank() || outcomeCode.isBlank())
            throw new IllegalArgumentException("decision type and outcome are required");
        if (!decision.authorized() || !mandateId.equals(decision.mandateId())
                || !decision.permittedOutcomes().contains(outcomeCode))
            throw new IllegalArgumentException("authority result does not grant the requested outcome");
    }
}
