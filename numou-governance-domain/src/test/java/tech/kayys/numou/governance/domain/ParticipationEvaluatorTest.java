package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ParticipationEvaluatorTest {
    private final Instant now = Instant.parse("2026-12-29T00:00:00Z");
    private final ActorRef actor = new ActorRef("person:1");
    private final SubjectRef subject = new SubjectRef("venture", "venture:1");
    private final ParticipationEvaluator evaluator = new ParticipationEvaluator();

    @Test void blocksActiveConflictForMatchingSubjectAndDecision() {
        var conflict = new ConflictOfInterest(UUID.randomUUID(), actor, subject, "INVESTMENT_APPROVAL",
                null, ConflictOfInterest.Status.DECLARED, now.minusSeconds(60), null);
        var result = evaluator.evaluate(actor, "case:1", subject, "INVESTMENT_APPROVAL",
                List.of(conflict), List.of(), now);
        assertFalse(result.eligible());
        assertEquals(ParticipationDecision.Reason.ACTIVE_CONFLICT, result.reason());
    }

    @Test void blocksActiveRecusalEvenWithoutConflictDeclaration() {
        var recusal = new Recusal(UUID.randomUUID(), actor, "case:1", null, null,
                "Declared personal interest", now.minusSeconds(60), null, Recusal.Status.ACTIVE);
        var result = evaluator.evaluate(actor, "case:1", subject, "INVESTMENT_APPROVAL",
                List.of(), List.of(recusal), now);
        assertFalse(result.eligible());
        assertEquals(ParticipationDecision.Reason.ACTIVE_RECUSAL, result.reason());
    }

    @Test void allowsResolvedConflict() {
        var conflict = new ConflictOfInterest(UUID.randomUUID(), actor, subject, null, null,
                ConflictOfInterest.Status.RESOLVED, now.minusSeconds(60), null);
        assertTrue(evaluator.evaluate(actor, "case:1", subject, "INVESTMENT_APPROVAL",
                List.of(conflict), List.of(), now).eligible());
    }

    @Test void doesNotApplyConflictOutsideItsDecisionScope() {
        var conflict = new ConflictOfInterest(UUID.randomUUID(), actor, subject, "CONTRACT_REVIEW",
                null, ConflictOfInterest.Status.CONFIRMED, now.minusSeconds(60), null);
        assertTrue(evaluator.evaluate(actor, "case:1", subject, "INVESTMENT_APPROVAL",
                List.of(conflict), List.of(), now).eligible());
    }
}
