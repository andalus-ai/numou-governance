package tech.kayys.numou.governance.domain;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Pure ballot evaluator. The caller must supply voters already cleared for participation. */
public final class GovernanceDecisionEvaluator {
    public DecisionEvaluation evaluate(java.util.UUID caseId, QuorumPolicy policy, Set<ActorRef> eligibleVoters,
                                       List<GovernanceVote> votes) {
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(eligibleVoters, "eligibleVoters");
        Objects.requireNonNull(votes, "votes");
        if (eligibleVoters.size() < policy.minimumEligibleVoters())
            return result(DecisionEvaluation.Result.NO_QUORUM, eligibleVoters.size(), 0, 0, 0, 0,
                    "minimum eligible voter count not met");

        Set<ActorRef> seen = new HashSet<>();
        int approve = 0, reject = 0, abstain = 0;
        for (GovernanceVote vote : votes) {
            if (!caseId.equals(vote.caseId()))
                throw new IllegalArgumentException("ballot belongs to a different governance case");
            if (!eligibleVoters.contains(vote.voter()))
                throw new IllegalArgumentException("ballot cast by an ineligible participant");
            if (!seen.add(vote.voter()))
                throw new IllegalArgumentException("duplicate ballot from a participant");
            switch (vote.choice()) {
                case APPROVE -> approve++;
                case REJECT -> reject++;
                case ABSTAIN -> abstain++;
            }
        }
        int cast = seen.size();
        if (cast < policy.minimumVotes())
            return result(DecisionEvaluation.Result.NO_QUORUM, eligibleVoters.size(), cast,
                    approve, reject, abstain, "minimum vote count not met");
        if (approve == reject)
            return result(DecisionEvaluation.Result.TIED, eligibleVoters.size(), cast,
                    approve, reject, abstain, "affirmative and negative votes are tied");
        int decisive = approve + reject;
        BigDecimal ratio = BigDecimal.valueOf(approve).divide(BigDecimal.valueOf(decisive), 8,
                java.math.RoundingMode.HALF_UP);
        boolean passed = ratio.compareTo(policy.minimumAffirmativeRatio()) >= 0;
        return result(passed ? DecisionEvaluation.Result.APPROVED : DecisionEvaluation.Result.REJECTED,
                eligibleVoters.size(), cast, approve, reject, abstain,
                passed ? "affirmative threshold met" : "affirmative threshold not met");
    }

    private static DecisionEvaluation result(DecisionEvaluation.Result result, int eligible, int cast,
                                             int approve, int reject, int abstain, String reason) {
        return new DecisionEvaluation(result, eligible, cast, approve, reject, abstain, reason);
    }
}