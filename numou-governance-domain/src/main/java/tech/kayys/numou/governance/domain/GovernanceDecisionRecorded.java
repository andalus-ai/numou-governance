package tech.kayys.numou.governance.domain;

import tech.kayys.numou.event.domain.BusinessEvent;
import tech.kayys.numou.event.domain.valueobject.EventVersion;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Versioned public integration contract for a committed governance decision.
 *
 * The subject is a typed reference owned by another bounded context. Consumers
 * must not infer subject identity from case numbers, titles or outcome text.
 * Persistence implementations must append this event to the platform
 * transactional outbox in the same transaction as the decision and case transition.
 */
public record GovernanceDecisionRecorded(
        UUID eventId,
        String tenantId,
        SubjectRef subject,
        String decisionType,
        GovernanceDecision decision,
        ActorRef recordedBy,
        Instant occurredAt,
        String correlationId) implements BusinessEvent {

    public static final String EVENT_TYPE = "governance.decision.recorded";
    public static final EventVersion EVENT_VERSION = EventVersion.V1;

    public GovernanceDecisionRecorded {
        Objects.requireNonNull(eventId, "eventId");
        tenantId = required(tenantId, "tenantId");
        Objects.requireNonNull(subject, "subject");
        decisionType = required(decisionType, "decisionType");
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(occurredAt, "occurredAt");
        correlationId = required(correlationId, "correlationId");
        UUID expectedEventId = UUID.nameUUIDFromBytes(
                ("numou-governance:decision-recorded:" + decision.id())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (!eventId.equals(expectedEventId))
            throw new IllegalArgumentException("event ID must be stable for the immutable decision");
        if (!occurredAt.equals(decision.decidedAt()))
            throw new IllegalArgumentException("event time must equal the decision timestamp");
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    @Override
    public EventVersion eventVersion() {
        return EVENT_VERSION;
    }

    private static String required(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
        return value.trim();
    }
}
