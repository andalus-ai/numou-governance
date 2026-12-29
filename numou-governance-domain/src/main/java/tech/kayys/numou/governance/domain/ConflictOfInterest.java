package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Disclosed or assessed conflict; governance stores the declaration, not private evidence files. */
public record ConflictOfInterest(UUID id, ActorRef actor, SubjectRef relatedSubject,
                                 String decisionType, String governanceCaseId,
                                 Status status, Instant validFrom, Instant validUntil) {
    public ConflictOfInterest {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(validFrom, "validFrom");
        if (decisionType != null && decisionType.isBlank()) throw new IllegalArgumentException("decisionType must not be blank");
        if (governanceCaseId != null && governanceCaseId.isBlank()) throw new IllegalArgumentException("governanceCaseId must not be blank");
        if (validUntil != null && !validUntil.isAfter(validFrom)) throw new IllegalArgumentException("validUntil must be after validFrom");
    }
    public boolean activeAt(Instant at) {
        return !at.isBefore(validFrom) && (validUntil == null || at.isBefore(validUntil))
                && (status == Status.DECLARED || status == Status.CONFIRMED);
    }
    public enum Status { DECLARED, CONFIRMED, RESOLVED, DISMISSED }
}
