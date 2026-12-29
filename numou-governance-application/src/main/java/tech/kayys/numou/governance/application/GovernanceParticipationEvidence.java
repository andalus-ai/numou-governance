package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ActorRef;
import tech.kayys.numou.governance.domain.ParticipationDecision;
import java.util.Objects;
import java.util.UUID;

/** Participation result explicitly bound to the actor and governance case it evaluated. */
public record GovernanceParticipationEvidence(UUID caseId, ActorRef actor,
                                               ParticipationDecision decision) {
    public GovernanceParticipationEvidence {
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(decision, "decision");
    }
}
