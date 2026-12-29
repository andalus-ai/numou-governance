package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Versioned authority scope and decision constraints. */
public record Mandate(UUID id, UUID frameworkId, UUID bodyId, String decisionType,
                      Set<String> allowedOutcomes, Instant validFrom, Instant validUntil,
                      int revision, boolean active) {
    public Mandate {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(bodyId, "bodyId");
        Objects.requireNonNull(decisionType, "decisionType");
        allowedOutcomes = Set.copyOf(Objects.requireNonNull(allowedOutcomes, "allowedOutcomes"));
        Objects.requireNonNull(validFrom, "validFrom");
        if (decisionType.isBlank() || allowedOutcomes.isEmpty()) throw new IllegalArgumentException("decision type and outcomes are required");
        if (validUntil != null && !validUntil.isAfter(validFrom)) throw new IllegalArgumentException("validUntil must be after validFrom");
        if (revision < 1) throw new IllegalArgumentException("revision must be positive");
    }
    public boolean effectiveAt(Instant at) {
        return active && !at.isBefore(validFrom) && (validUntil == null || at.isBefore(validUntil));
    }
}
