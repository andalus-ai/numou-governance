package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceBodyProfileTest {
    private final UUID id = UUID.randomUUID();
    private final UUID frameworkId = UUID.randomUUID();
    private final UUID bodyId = UUID.randomUUID();
    private final QuorumPolicy quorum = new QuorumPolicy(3, 2, new BigDecimal("0.60"));

    @Test void shariaCouncilIsAProfileNotASeparateDecisionEngine() {
        var profile = new GovernanceBodyProfile(id, frameworkId, bodyId,
                GovernanceBodyProfile.ProfileKind.SHARIA_COUNCIL, GovernanceBodyProfile.DecisionMode.ADVISORY,
                Set.of(GovernanceDecision.Nature.OPINION, GovernanceDecision.Nature.RECOMMENDATION),
                null, true, true, 1, true);
        assertEquals(GovernanceBodyProfile.ProfileKind.SHARIA_COUNCIL, profile.kind());
        assertTrue(profile.participationClearanceRequired());
        assertTrue(profile.rationaleRequired());
        assertNull(profile.quorumPolicy());
    }

    @Test void advisoryProfileCannotIssueBindingOutcome() {
        assertThrows(IllegalArgumentException.class, () -> new GovernanceBodyProfile(
                id, frameworkId, bodyId, GovernanceBodyProfile.ProfileKind.ADVISORY_COUNCIL,
                GovernanceBodyProfile.DecisionMode.ADVISORY,
                Set.of(GovernanceDecision.Nature.RECOMMENDATION, GovernanceDecision.Nature.BINDING_RESOLUTION),
                null, true, true, 1, true));
    }

    @Test void votingProfileRequiresQuorumAndCannotIssueOpinion() {
        assertThrows(IllegalArgumentException.class, () -> new GovernanceBodyProfile(
                id, frameworkId, bodyId, GovernanceBodyProfile.ProfileKind.GENERAL_COUNCIL,
                GovernanceBodyProfile.DecisionMode.VOTING, Set.of(GovernanceDecision.Nature.OPINION),
                quorum, true, true, 1, true));
        assertThrows(IllegalArgumentException.class, () -> new GovernanceBodyProfile(
                id, frameworkId, bodyId, GovernanceBodyProfile.ProfileKind.GENERAL_COUNCIL,
                GovernanceBodyProfile.DecisionMode.VOTING, Set.of(GovernanceDecision.Nature.APPROVAL),
                null, true, true, 1, true));
    }

    @Test void consensusProfileRequiresQuorumPolicy() {
        assertThrows(IllegalArgumentException.class, () -> new GovernanceBodyProfile(
                id, frameworkId, bodyId, GovernanceBodyProfile.ProfileKind.BOARD,
                GovernanceBodyProfile.DecisionMode.CONSENSUS, Set.of(GovernanceDecision.Nature.APPROVAL),
                null, true, true, 1, true));
    }
}