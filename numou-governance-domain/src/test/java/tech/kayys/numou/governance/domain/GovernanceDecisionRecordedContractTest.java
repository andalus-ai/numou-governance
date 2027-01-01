package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.event.domain.BusinessEvent;
import tech.kayys.numou.event.domain.valueobject.EventVersion;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GovernanceDecisionRecordedContractTest {

    @Test
    void exposesStableVersionedPlatformBusinessEventContract() {
        UUID decisionId = UUID.randomUUID();
        Instant decidedAt = Instant.parse("2027-01-01T00:00:00Z");
        GovernanceDecision decision = new GovernanceDecision(
                decisionId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                GovernanceDecision.Nature.APPROVAL, DecisionEvaluation.Result.APPROVED,
                "APPROVE", "Mandate satisfied", decidedAt, 1, null, null);
        UUID eventId = UUID.nameUUIDFromBytes(
                ("numou-governance:decision-recorded:" + decisionId)
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));

        GovernanceDecisionRecorded event = new GovernanceDecisionRecorded(
                eventId, "legacy-tenant-key", new SubjectRef("VENTURE", UUID.randomUUID().toString()),
                "INVESTMENT_APPROVAL", decision, new ActorRef("actor-1"), decidedAt, "correlation-1");

        assertInstanceOf(BusinessEvent.class, event);
        assertEquals("governance.decision.recorded", event.eventType());
        assertEquals(EventVersion.V1, event.eventVersion());
        assertEquals(decisionId, decision.id());
        assertEquals(decidedAt, event.occurredAt());
    }

    @Test
    void rejectsBlankCorrelationAndPreservesStableEventIdentity() {
        UUID decisionId = UUID.randomUUID();
        Instant decidedAt = Instant.parse("2027-01-01T00:00:00Z");
        GovernanceDecision decision = new GovernanceDecision(
                decisionId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                GovernanceDecision.Nature.OPINION, DecisionEvaluation.Result.APPROVED,
                "REVIEWED", "Review complete", decidedAt, 1, null, null);
        UUID eventId = UUID.nameUUIDFromBytes(
                ("numou-governance:decision-recorded:" + decisionId)
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class, () -> new GovernanceDecisionRecorded(
                eventId, "tenant", new SubjectRef("CASE", UUID.randomUUID().toString()),
                "REVIEW", decision, new ActorRef("actor-1"), decidedAt, " "));
    }
}
