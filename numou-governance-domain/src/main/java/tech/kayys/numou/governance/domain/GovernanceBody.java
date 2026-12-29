package tech.kayys.numou.governance.domain;

import java.util.Objects;
import java.util.UUID;

/** Collective governance or review body; semantics come from its mandate. */
public record GovernanceBody(UUID id, UUID frameworkId, String name, BodyType type, boolean active) {
    public GovernanceBody {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        if (name.isBlank()) throw new IllegalArgumentException("name must not be blank");
    }
    public enum BodyType { BOARD, COUNCIL, COMMITTEE, ASSEMBLY, REVIEW_PANEL, OTHER }
}
