package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Lifecycle record for a matter submitted to a governance framework. */
public record GovernanceCase(UUID id, UUID frameworkId, UUID mandateId, String caseNumber,
                             String title, String decisionType, ActorRef openedBy,
                             Instant openedAt, Status status, int revision) {
    public GovernanceCase {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(mandateId, "mandateId");
        Objects.requireNonNull(caseNumber, "caseNumber");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(decisionType, "decisionType");
        Objects.requireNonNull(openedBy, "openedBy");
        Objects.requireNonNull(openedAt, "openedAt");
        Objects.requireNonNull(status, "status");
        if (caseNumber.isBlank() || title.isBlank() || decisionType.isBlank())
            throw new IllegalArgumentException("case number, title and decision type are required");
        if (revision < 1) throw new IllegalArgumentException("revision must be positive");
    }

    public GovernanceCase beginDeliberation() {
        if (status != Status.OPEN) throw new IllegalStateException("only an open case can enter deliberation");
        return new GovernanceCase(id, frameworkId, mandateId, caseNumber, title, decisionType,
                openedBy, openedAt, Status.DELIBERATING, revision + 1);
    }

    public GovernanceCase close(Instant at) {
        Objects.requireNonNull(at, "at");
        if (status != Status.DELIBERATING) throw new IllegalStateException("only a deliberating case can close");
        if (at.isBefore(openedAt)) throw new IllegalArgumentException("close time precedes case opening");
        return new GovernanceCase(id, frameworkId, mandateId, caseNumber, title, decisionType,
                openedBy, openedAt, Status.CLOSED, revision + 1);
    }

    public enum Status { OPEN, DELIBERATING, CLOSED, WITHDRAWN }
}