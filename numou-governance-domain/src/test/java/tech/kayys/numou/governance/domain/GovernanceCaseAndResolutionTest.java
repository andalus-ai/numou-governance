package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceCaseAndResolutionTest {
    private final Instant now = Instant.parse("2026-12-29T00:00:00Z");

    @Test void caseTransitionsAreExplicitAndReturnNewRevisions() {
        var opened = new GovernanceCase(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "GOV-001", "Annual plan", "PLAN_APPROVAL", new ActorRef("person:owner"),
                now, GovernanceCase.Status.OPEN, 1);
        var deliberating = opened.beginDeliberation();
        var closed = deliberating.close(now.plusSeconds(60));
        assertEquals(GovernanceCase.Status.OPEN, opened.status());
        assertEquals(2, deliberating.revision());
        assertEquals(GovernanceCase.Status.CLOSED, closed.status());
        assertThrows(IllegalStateException.class, opened::beginDeliberation);
    }

    @Test void onlyApprovedBindingDecisionCanIssueResolution() {
        var approved = decision(GovernanceDecision.Nature.BINDING_RESOLUTION, DecisionEvaluation.Result.APPROVED);
        var resolution = GovernanceResolution.issue(UUID.randomUUID(), approved, "RES-001", "Adoption",
                "The proposal is adopted.", now, now);
        assertEquals(approved.id(), resolution.decisionId());
        var opinion = decision(GovernanceDecision.Nature.OPINION, DecisionEvaluation.Result.APPROVED);
        assertThrows(IllegalArgumentException.class, () -> GovernanceResolution.issue(UUID.randomUUID(),
                opinion, "RES-002", "Opinion", "Not binding.", now, now));
    }

    @Test void supersedingDecisionRequiresReasonAndDoesNotMutateOriginal() {
        var original = decision(GovernanceDecision.Nature.APPROVAL, DecisionEvaluation.Result.APPROVED);
        var corrected = new GovernanceDecision(UUID.randomUUID(), original.caseId(), original.frameworkId(),
                original.mandateId(), GovernanceDecision.Nature.APPROVAL, DecisionEvaluation.Result.REJECTED,
                "REJECT", "Corrected after appeal", now.plusSeconds(10), 2, original.id(), "Appeal upheld");
        assertEquals(DecisionEvaluation.Result.APPROVED, original.result());
        assertEquals(original.id(), corrected.supersedesDecisionId());
        assertThrows(IllegalArgumentException.class, () -> new GovernanceDecision(UUID.randomUUID(),
                original.caseId(), original.frameworkId(), original.mandateId(),
                GovernanceDecision.Nature.APPROVAL, DecisionEvaluation.Result.REJECTED, "REJECT", "Correction",
                now, 2, original.id(), null));
    }

    private GovernanceDecision decision(GovernanceDecision.Nature nature, DecisionEvaluation.Result result) {
        return new GovernanceDecision(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                nature, result, result.name(), "Decision rationale", now, 1, null, null);
    }
}