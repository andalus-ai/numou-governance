package tech.kayys.numou.governance.domain;

import java.math.BigDecimal;
import java.util.Objects;

/** Decision-specific quorum and affirmative-vote threshold. */
public record QuorumPolicy(int minimumEligibleVoters, int minimumVotes,
                           BigDecimal minimumAffirmativeRatio) {
    public QuorumPolicy {
        Objects.requireNonNull(minimumAffirmativeRatio, "minimumAffirmativeRatio");
        if (minimumEligibleVoters < 1 || minimumVotes < 1 || minimumVotes > minimumEligibleVoters)
            throw new IllegalArgumentException("invalid quorum counts");
        if (minimumAffirmativeRatio.compareTo(BigDecimal.ZERO) <= 0
                || minimumAffirmativeRatio.compareTo(BigDecimal.ONE) > 0)
            throw new IllegalArgumentException("affirmative ratio must be in (0, 1]");
    }
}