package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable ballot. Eligibility and recusal are resolved before ballot evaluation. */
public record GovernanceVote(UUID id, UUID caseId, ActorRef voter, Choice choice, Instant castAt) {
    public GovernanceVote {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(voter, "voter");
        Objects.requireNonNull(choice, "choice");
        Objects.requireNonNull(castAt, "castAt");
    }
    public enum Choice { APPROVE, REJECT, ABSTAIN }
}