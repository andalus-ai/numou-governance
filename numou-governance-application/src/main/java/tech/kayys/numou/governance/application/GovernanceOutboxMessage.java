package tech.kayys.numou.governance.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable transport-neutral representation of a committed governance event. */
public record GovernanceOutboxMessage(
        String tenantId, UUID eventId, String eventType, int schemaVersion,
        String subjectType, String subjectValue, String decisionType,
        Instant occurredAt, String payloadJson, int attempts) {
    public GovernanceOutboxMessage {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(subjectType, "subjectType");
        Objects.requireNonNull(subjectValue, "subjectValue");
        Objects.requireNonNull(decisionType, "decisionType");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(payloadJson, "payloadJson");
        if (tenantId.isBlank() || eventType.isBlank() || subjectType.isBlank()
                || subjectValue.isBlank() || decisionType.isBlank())
            throw new IllegalArgumentException("outbox identity fields must not be blank");
        if (schemaVersion < 1 || attempts < 1)
            throw new IllegalArgumentException("schemaVersion and attempts must be positive");
    }
}
