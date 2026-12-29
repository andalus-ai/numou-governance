package tech.kayys.numou.governance.domain;

import java.util.Objects;
import java.util.UUID;

/** Governance configuration attached to a governed subject. */
public record GovernanceFramework(UUID id, SubjectRef subject, String name, int revision, boolean active) {
    public GovernanceFramework {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) throw new IllegalArgumentException("name must not be blank");
        if (revision < 1) throw new IllegalArgumentException("revision must be positive");
    }
}
