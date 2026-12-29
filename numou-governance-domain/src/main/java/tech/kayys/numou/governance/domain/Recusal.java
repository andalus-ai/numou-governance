package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Explicit prohibition on participation in a case or scoped decision. */
public record Recusal(UUID id, ActorRef actor, String governanceCaseId,
                      SubjectRef governedSubject, String decisionType, String reason,
                      Instant validFrom, Instant validUntil, Status status) {
    public Recusal {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(validFrom, "validFrom");
        Objects.requireNonNull(status, "status");
        if (reason.isBlank()) throw new IllegalArgumentException("reason must not be blank");
        if (governanceCaseId != null && governanceCaseId.isBlank()) throw new IllegalArgumentException("governanceCaseId must not be blank");
        if (decisionType != null && decisionType.isBlank()) throw new IllegalArgumentException("decisionType must not be blank");
        if (validUntil != null && !validUntil.isAfter(validFrom)) throw new IllegalArgumentException("validUntil must be after validFrom");
    }
    public boolean activeAt(Instant at) {
        return status == Status.ACTIVE && !at.isBefore(validFrom)
                && (validUntil == null || at.isBefore(validUntil));
    }
    public enum Status { ACTIVE, WITHDRAWN, EXPIRED }
}
