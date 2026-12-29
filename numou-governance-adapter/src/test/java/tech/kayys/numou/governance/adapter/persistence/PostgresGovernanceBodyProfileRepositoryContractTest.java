package tech.kayys.numou.governance.adapter.persistence;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.governance.domain.GovernanceBodyProfile;
import tech.kayys.numou.governance.domain.GovernanceDecision;
import tech.kayys.numou.governance.domain.QuorumPolicy;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PostgresGovernanceBodyProfileRepositoryContractTest {

    @Test
    void profileRevisionMustBePositiveBeforePersistence() {
        assertThrows(IllegalArgumentException.class, () -> new GovernanceBodyProfile(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                GovernanceBodyProfile.ProfileKind.BOARD,
                GovernanceBodyProfile.DecisionMode.VOTING,
                Set.of(GovernanceDecision.Nature.APPROVAL),
                new QuorumPolicy(3, 2, new BigDecimal("0.50")),
                true, true, 0, true));
    }

    @Test
    void advisoryProfileCannotPersistBindingOutcomes() {
        assertThrows(IllegalArgumentException.class, () -> new GovernanceBodyProfile(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                GovernanceBodyProfile.ProfileKind.ADVISORY_COUNCIL,
                GovernanceBodyProfile.DecisionMode.ADVISORY,
                Set.of(GovernanceDecision.Nature.OPINION, GovernanceDecision.Nature.APPROVAL),
                null, true, true, 1, true));
    }

    @Test
    void profileRevisionIsStoredAsAStablePositiveNumber() {
        GovernanceBodyProfile profile = new GovernanceBodyProfile(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                GovernanceBodyProfile.ProfileKind.BOARD,
                GovernanceBodyProfile.DecisionMode.VOTING,
                Set.of(GovernanceDecision.Nature.APPROVAL),
                new QuorumPolicy(3, 2, new BigDecimal("0.50")),
                true, true, 2, true);
        assertEquals(2, profile.revision());
    }
}