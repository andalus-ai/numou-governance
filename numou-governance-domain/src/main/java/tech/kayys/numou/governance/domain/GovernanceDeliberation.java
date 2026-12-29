package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A scheduled or convened session in which a governance case is considered. */
public record GovernanceDeliberation(UUID id, UUID caseId, UUID bodyId, String sessionReference,
                                     Instant startedAt, Instant endedAt, ActorRef chair,
                                     Status status, int revision) {
    public GovernanceDeliberation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(bodyId, "bodyId");
        Objects.requireNonNull(sessionReference, "sessionReference");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(chair, "chair");
        Objects.requireNonNull(status, "status");
        if (sessionReference.isBlank()) throw new IllegalArgumentException("session reference is required");
        if (revision < 1) throw new IllegalArgumentException("revision must be positive");
        if (endedAt != null && endedAt.isBefore(startedAt))
            throw new IllegalArgumentException("session end precedes start");
        if ((status == Status.CLOSED) != (endedAt != null))
            throw new IllegalArgumentException("closed sessions require an end time; open sessions must not have one");
    }

    public GovernanceDeliberation close(Instant at) {
        Objects.requireNonNull(at, "at");
        if (status != Status.OPEN) throw new IllegalStateException("only an open session can close");
        if (at.isBefore(startedAt)) throw new IllegalArgumentException("session end precedes start");
        return new GovernanceDeliberation(id, caseId, bodyId, sessionReference, startedAt,
                at, chair, Status.CLOSED, revision + 1);
    }

    public enum Status { OPEN, CLOSED }
}