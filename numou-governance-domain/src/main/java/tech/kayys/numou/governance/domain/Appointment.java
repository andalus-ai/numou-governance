package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Effective-dated appointment of a canonical subject to a governance body. */
public record Appointment(UUID id, UUID bodyId, ActorRef appointee, String role,
                           Instant validFrom, Instant validUntil, boolean active) {
    public Appointment {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bodyId, "bodyId");
        Objects.requireNonNull(appointee, "appointee");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(validFrom, "validFrom");
        if (role.isBlank()) throw new IllegalArgumentException("role must not be blank");
        if (validUntil != null && !validUntil.isAfter(validFrom)) throw new IllegalArgumentException("validUntil must be after validFrom");
    }
    public boolean effectiveAt(Instant at) {
        return active && !at.isBefore(validFrom) && (validUntil == null || at.isBefore(validUntil));
    }
}
