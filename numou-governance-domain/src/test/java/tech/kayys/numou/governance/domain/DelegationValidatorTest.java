package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class DelegationValidatorTest {
    private final Instant now = Instant.parse("2026-12-29T00:00:00Z");
    private final UUID framework = UUID.randomUUID();
    private final ActorRef principal = new ActorRef("person:principal");
    private final ActorRef delegate = new ActorRef("person:delegate");

    private AuthorityAssignment grant(ActorRef holder, Set<String> outcomes, Instant from, Instant until, UUID parent) {
        return new AuthorityAssignment(UUID.randomUUID(), framework, holder, "BUDGET_APPROVAL",
                outcomes, from, until, parent, true);
    }

    @Test void acceptsContainedNonEscalatingDelegationChain() {
        var root = grant(principal, Set.of("APPROVE", "REJECT"), now.minusSeconds(100), now.plusSeconds(100), null);
        var child = grant(delegate, Set.of("APPROVE"), now.minusSeconds(50), now.plusSeconds(50), root.id());
        var result = new DelegationValidator().validate(child, List.of(root, child), now);
        assertTrue(result.valid());
        assertEquals(root.id(), result.rootAssignmentId());
        assertEquals(1, result.chainDepth());
    }

    @Test void rejectsOutcomeEscalation() {
        var root = grant(principal, Set.of("APPROVE"), now.minusSeconds(100), null, null);
        var child = grant(delegate, Set.of("APPROVE", "REJECT"), now.minusSeconds(50), null, root.id());
        assertEquals(DelegationDecision.Reason.OUTCOME_ESCALATION,
                new DelegationValidator().validate(child, List.of(root, child), now).reason());
    }

    @Test void rejectsValidityEscalation() {
        var root = grant(principal, Set.of("APPROVE"), now.minusSeconds(100), now.plusSeconds(10), null);
        var child = grant(delegate, Set.of("APPROVE"), now.minusSeconds(50), now.plusSeconds(20), root.id());
        assertEquals(DelegationDecision.Reason.VALIDITY_ESCALATION,
                new DelegationValidator().validate(child, List.of(root, child), now).reason());
    }

    @Test void rejectsMissingDelegator() {
        var child = grant(delegate, Set.of("APPROVE"), now.minusSeconds(50), null, UUID.randomUUID());
        assertEquals(DelegationDecision.Reason.DELEGATOR_NOT_FOUND,
                new DelegationValidator().validate(child, List.of(child), now).reason());
    }

    @Test void rejectsInactiveDelegator() {
        var root = grant(principal, Set.of("APPROVE"), now.minusSeconds(100), now.minusSeconds(1), null);
        var child = grant(delegate, Set.of("APPROVE"), now.minusSeconds(50), null, root.id());
        assertEquals(DelegationDecision.Reason.INACTIVE_DELEGATOR,
                new DelegationValidator().validate(child, List.of(root, child), now).reason());
    }
}
