package tech.kayys.numou.governance.domain;

import java.util.Objects;

public record DecisionEvaluation(Result result, int eligibleVoters, int votesCast,
                                 int approvals, int rejections, int abstentions,
                                 String reason) {
    public DecisionEvaluation {
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(reason, "reason");
    }
    public enum Result { APPROVED, REJECTED, NO_QUORUM, TIED }
}