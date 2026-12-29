package tech.kayys.numou.governance.domain;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Versioned operating profile for a governance body.
 *
 * The profile configures deliberation and output semantics; mandate remains the
 * source of legal/business authority. A Sharia council is a profile variant only:
 * methodology and Sharia rulings remain owned by numou-sharia.
 */
public record GovernanceBodyProfile(UUID id, UUID frameworkId, UUID bodyId,
        ProfileKind kind, DecisionMode decisionMode,
        Set<GovernanceDecision.Nature> permittedDecisionNatures,
        QuorumPolicy quorumPolicy, boolean rationaleRequired,
        boolean participationClearanceRequired, int revision, boolean active) {
    public GovernanceBodyProfile {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(bodyId, "bodyId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(decisionMode, "decisionMode");
        permittedDecisionNatures = Set.copyOf(Objects.requireNonNull(permittedDecisionNatures, "permittedDecisionNatures"));
        if (permittedDecisionNatures.isEmpty()) throw new IllegalArgumentException("at least one decision nature is required");
        if (revision < 1) throw new IllegalArgumentException("revision must be positive");
        if (decisionMode == DecisionMode.ADVISORY && quorumPolicy != null)
            throw new IllegalArgumentException("advisory profiles do not use voting quorum");
        if (decisionMode != DecisionMode.ADVISORY && quorumPolicy == null)
            throw new IllegalArgumentException("voting profiles require a quorum policy");
        if (decisionMode == DecisionMode.ADVISORY && permittedDecisionNatures.stream().anyMatch(n ->
                n == GovernanceDecision.Nature.APPROVAL || n == GovernanceDecision.Nature.REJECTION
                        || n == GovernanceDecision.Nature.BINDING_RESOLUTION))
            throw new IllegalArgumentException("advisory profiles cannot issue binding outcomes");
        if (decisionMode == DecisionMode.VOTING && permittedDecisionNatures.contains(GovernanceDecision.Nature.OPINION))
            throw new IllegalArgumentException("voting profiles cannot issue advisory opinions");
    }
    public enum ProfileKind { BOARD, EXECUTIVE_COMMITTEE, ADVISORY_COUNCIL, SHARIA_COUNCIL,
        TECHNICAL_REVIEW_PANEL, RISK_COMMITTEE, GENERAL_COUNCIL, CUSTOM }
    public enum DecisionMode { VOTING, CONSENSUS, ADVISORY }
}