package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Direct or delegated, time-bounded authority assigned to one actor. */
public record AuthorityAssignment(UUID id, UUID frameworkId, ActorRef holder, String decisionType,
                                  Set<String> allowedOutcomes, Instant validFrom, Instant validUntil,
                                  UUID delegatedFromAssignmentId, boolean active) {
    public AuthorityAssignment {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(holder, "holder");
        Objects.requireNonNull(decisionType, "decisionType");
        allowedOutcomes = Set.copyOf(Objects.requireNonNull(allowedOutcomes, "allowedOutcomes"));
        Objects.requireNonNull(validFrom, "validFrom");
        if (decisionType.isBlank() || allowedOutcomes.isEmpty()) throw new IllegalArgumentException("decision type and outcomes are required");
        if (validUntil != null && !validUntil.isAfter(validFrom)) throw new IllegalArgumentException("validUntil must be after validFrom");
        if (id.equals(delegatedFromAssignmentId)) throw new IllegalArgumentException("assignment cannot delegate from itself");
    }
    public boolean effectiveAt(Instant at) {
        return active && !at.isBefore(validFrom) && (validUntil == null || at.isBefore(validUntil));
    }
}
