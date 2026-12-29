package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceDecisionEvaluatorTest {
    private final GovernanceDecisionEvaluator evaluator = new GovernanceDecisionEvaluator();
    private final ActorRef a = new ActorRef("person:a");
    private final ActorRef b = new ActorRef("person:b");
    private final ActorRef c = new ActorRef("person:c");
    private final UUID caseId = UUID.randomUUID();
    private GovernanceVote vote(ActorRef actor, GovernanceVote.Choice choice) {
        return new GovernanceVote(UUID.randomUUID(), caseId, actor, choice, Instant.parse("2026-12-29T00:00:00Z"));
    }

    @Test void approvesWhenQuorumAndAffirmativeThresholdAreMet() {
        var policy = new QuorumPolicy(3, 2, new BigDecimal("0.60"));
        var result = evaluator.evaluate(caseId, policy, Set.of(a,b,c), List.of(
                vote(a, GovernanceVote.Choice.APPROVE), vote(b, GovernanceVote.Choice.APPROVE),
                vote(c, GovernanceVote.Choice.REJECT)));
        assertEquals(DecisionEvaluation.Result.APPROVED, result.result());
        assertEquals(3, result.votesCast());
    }

    @Test void abstentionsCountTowardQuorumButNotAffirmativeRatio() {
        var d = new ActorRef("person:d");
        var policy = new QuorumPolicy(4, 4, new BigDecimal("0.60"));
        var result = evaluator.evaluate(caseId, policy, Set.of(a,b,c,d), List.of(
                vote(a, GovernanceVote.Choice.APPROVE), vote(b, GovernanceVote.Choice.ABSTAIN),
                vote(c, GovernanceVote.Choice.REJECT), vote(d, GovernanceVote.Choice.REJECT)));
        assertEquals(DecisionEvaluation.Result.REJECTED, result.result());
    }

    @Test void reportsNoQuorumWhenMinimumVoteCountIsNotMet() {
        var policy = new QuorumPolicy(3, 2, new BigDecimal("0.50"));
        var result = evaluator.evaluate(caseId, policy, Set.of(a,b,c), List.of(vote(a, GovernanceVote.Choice.APPROVE)));
        assertEquals(DecisionEvaluation.Result.NO_QUORUM, result.result());
    }

    @Test void rejectsDuplicateAndIneligibleBallots() {
        var policy = new QuorumPolicy(2, 1, new BigDecimal("0.50"));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(caseId, policy, Set.of(a,b),
                List.of(vote(a, GovernanceVote.Choice.APPROVE), vote(a, GovernanceVote.Choice.REJECT))));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(caseId, policy, Set.of(a,b),
                List.of(vote(c, GovernanceVote.Choice.APPROVE))));
    }

    @Test void rejectsBallotsFromAnotherCase() {
        var policy = new QuorumPolicy(2, 1, new BigDecimal("0.50"));
        var foreign = new GovernanceVote(UUID.randomUUID(), UUID.randomUUID(), a,
                GovernanceVote.Choice.APPROVE, Instant.parse("2026-12-29T00:00:00Z"));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(caseId, policy, Set.of(a,b), List.of(foreign)));
    }

    @Test void reportsTieRatherThanSilentlyBreakingIt() {
        var policy = new QuorumPolicy(2, 2, new BigDecimal("0.50"));
        var result = evaluator.evaluate(caseId, policy, Set.of(a,b),
                List.of(vote(a, GovernanceVote.Choice.APPROVE), vote(b, GovernanceVote.Choice.REJECT)));
        assertEquals(DecisionEvaluation.Result.TIED, result.result());
    }
}