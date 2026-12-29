package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class AuthorityEvaluatorTest {
    private final AuthorityEvaluator evaluator = new AuthorityEvaluator();
    private final Instant now = Instant.parse("2026-12-29T00:00:00Z");
    private final UUID frameworkId = UUID.randomUUID();
    private final ActorRef actor = new ActorRef("identity:person-1");
    private final GovernanceFramework framework = new GovernanceFramework(frameworkId,
            new SubjectRef("venture", "venture-1"), "Venture governance", 1, true);
    private final Mandate mandate = new Mandate(UUID.randomUUID(), frameworkId, UUID.randomUUID(),
            "INVESTMENT_APPROVAL", Set.of("APPROVE", "REJECT"), now.minusSeconds(60), null, 1, true);
    private final Appointment appointment = new Appointment(UUID.randomUUID(), mandate.bodyId(),
            actor, "MEMBER", now.minusSeconds(60), null, true);
    private final AuthorityAssignment assignment = new AuthorityAssignment(UUID.randomUUID(), frameworkId,
            actor, "INVESTMENT_APPROVAL", Set.of("APPROVE"), now.minusSeconds(60), null, null, true);

    @Test void grantsOnlyAnEffectiveAndScopedOutcome() {
        var result = evaluator.evaluate(framework, mandate, appointment, List.of(assignment),
                actor, "INVESTMENT_APPROVAL", "APPROVE", now);
        assertTrue(result.authorized());
        assertEquals(AuthorityDecision.Reason.AUTHORIZED, result.reason());
    }

    @Test void rejectsOutcomeOutsideAssignmentEvenWhenMandateAllowsIt() {
        var result = evaluator.evaluate(framework, mandate, appointment, List.of(assignment),
                actor, "INVESTMENT_APPROVAL", "REJECT", now);
        assertFalse(result.authorized());
        assertEquals(AuthorityDecision.Reason.ASSIGNMENT_NOT_FOUND, result.reason());
    }

    @Test void acceptsDelegatedAuthorityOnlyWhenTheFullChainIsValid() {
        var principal = new ActorRef("identity:principal");
        var root = new AuthorityAssignment(UUID.randomUUID(), frameworkId, principal,
                "INVESTMENT_APPROVAL", Set.of("APPROVE", "REJECT"),
                now.minusSeconds(120), null, null, true);
        var delegated = new AuthorityAssignment(UUID.randomUUID(), frameworkId, actor,
                "INVESTMENT_APPROVAL", Set.of("APPROVE"),
                now.minusSeconds(60), null, root.id(), true);
        var result = evaluator.evaluate(framework, mandate, null, List.of(root, delegated),
                actor, "INVESTMENT_APPROVAL", "APPROVE", now);
        assertTrue(result.authorized());
        assertEquals(delegated.id(), result.assignmentId());
    }

    @Test void rejectsDelegationWhenTheAncestorIsMissing() {
        var delegated = new AuthorityAssignment(UUID.randomUUID(), frameworkId, actor,
                "INVESTMENT_APPROVAL", Set.of("APPROVE"),
                now.minusSeconds(60), null, UUID.randomUUID(), true);
        var result = evaluator.evaluate(framework, mandate, null, List.of(delegated),
                actor, "INVESTMENT_APPROVAL", "APPROVE", now);
        assertFalse(result.authorized());
        assertEquals(AuthorityDecision.Reason.DELEGATION_INVALID, result.reason());
    }

    @Test void rejectsExpiredAppointment() {
        var expired = new Appointment(appointment.id(), appointment.bodyId(), actor, "MEMBER",
                now.minusSeconds(120), now.minusSeconds(1), true);
        var result = evaluator.evaluate(framework, mandate, expired, List.of(assignment),
                actor, "INVESTMENT_APPROVAL", "APPROVE", now);
        assertFalse(result.authorized());
        assertEquals(AuthorityDecision.Reason.APPOINTMENT_INACTIVE, result.reason());
    }
}
