package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.GovernanceBody;
import tech.kayys.numou.governance.domain.GovernanceBodyProfile;
import tech.kayys.numou.governance.domain.Mandate;
import java.util.Objects;
import java.util.UUID;

/** Application-level registration and mandate/profile compatibility checks. */
public final class GovernanceBodyProfileService {
    private final GovernanceBodyProfileRepository profiles;
    private final GovernanceBodyRepository bodies;
    private final GovernanceMandateRepository mandates;

    public GovernanceBodyProfileService(GovernanceBodyProfileRepository profiles,
            GovernanceBodyRepository bodies, GovernanceMandateRepository mandates) {
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.bodies = Objects.requireNonNull(bodies, "bodies");
        this.mandates = Objects.requireNonNull(mandates, "mandates");
    }

    public void register(String tenantId, GovernanceBodyProfile profile) {
        Objects.requireNonNull(profile, "profile");
        GovernanceBody body = bodies.findBody(tenantId, profile.bodyId())
                .orElseThrow(() -> new IllegalArgumentException("governance body not found"));
        if (!body.active() || !body.frameworkId().equals(profile.frameworkId()))
            throw new IllegalArgumentException("profile body must be active and belong to the same framework");
        profiles.appendRevision(tenantId, profile);
    }

    /** Ensures the profile and mandate jointly permit the requested outcome; neither widens the other. */
    public GovernanceBodyProfile requireCompatible(String tenantId, UUID bodyId, UUID mandateId,
            String outcomeCode, java.time.Instant at) {
        GovernanceBodyProfile profile = profiles.findActiveForBody(tenantId, bodyId)
                .filter(GovernanceBodyProfile::active)
                .orElseThrow(() -> new IllegalArgumentException("active governance body profile not found"));
        Mandate mandate = mandates.findMandate(tenantId, mandateId)
                .orElseThrow(() -> new IllegalArgumentException("governance mandate not found"));
        if (!mandate.active() || !mandate.effectiveAt(at) || !mandate.bodyId().equals(bodyId)
                || !mandate.frameworkId().equals(profile.frameworkId()))
            throw new IllegalArgumentException("mandate is not effective for this body and framework");
        if (!mandate.allowedOutcomes().contains(outcomeCode))
            throw new IllegalArgumentException("mandate does not permit requested outcome");
        if (profile.decisionMode() == GovernanceBodyProfile.DecisionMode.ADVISORY
                && !profile.permittedDecisionNatures().contains(tech.kayys.numou.governance.domain.GovernanceDecision.Nature.OPINION)
                && !profile.permittedDecisionNatures().contains(tech.kayys.numou.governance.domain.GovernanceDecision.Nature.RECOMMENDATION))
            throw new IllegalArgumentException("advisory profile has no advisory decision nature");
        return profile;
    }
}