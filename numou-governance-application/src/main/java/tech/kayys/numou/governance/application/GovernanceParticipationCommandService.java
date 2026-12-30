package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.Recusal;
import java.util.Objects;
import java.util.UUID;

/** Application boundary for self-declarations and authorized status administration. */
public final class GovernanceParticipationCommandService {
    private final GovernanceParticipationCommandRepository repository;
    private final GovernanceParticipationCommandAuthorizer authorizer;

    public GovernanceParticipationCommandService(GovernanceParticipationCommandRepository repository,
                                                  GovernanceParticipationCommandAuthorizer authorizer) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer");
    }

    public int declareConflict(GovernanceExecutionContext context, ConflictOfInterest declaration) {
        requireActor(context, declaration.actor().value());
        if (declaration.status() != ConflictOfInterest.Status.DECLARED)
            throw new IllegalArgumentException("new conflict declarations must start DECLARED");
        return repository.declareConflict(context.tenantId(), declaration);
    }

    public int assessConflict(GovernanceExecutionContext context, UUID id, int expectedRevision,
                              ConflictOfInterest.Status nextStatus) {
        Objects.requireNonNull(context, "context");
        if (nextStatus == null || nextStatus == ConflictOfInterest.Status.DECLARED)
            throw new IllegalArgumentException("assessment must transition to CONFIRMED, RESOLVED or DISMISSED");
        authorizer.authorizeConflictAssessment(context, id, nextStatus);
        return repository.transitionConflict(context.tenantId(), id, expectedRevision, nextStatus);
    }

    public int declareRecusal(GovernanceExecutionContext context, Recusal declaration) {
        requireActor(context, declaration.actor().value());
        if (declaration.status() != Recusal.Status.ACTIVE)
            throw new IllegalArgumentException("new recusals must start ACTIVE");
        return repository.declareRecusal(context.tenantId(), declaration);
    }

    public int administerRecusal(GovernanceExecutionContext context, UUID id, int expectedRevision,
                                 Recusal.Status nextStatus) {
        Objects.requireNonNull(context, "context");
        if (nextStatus == null || nextStatus == Recusal.Status.ACTIVE)
            throw new IllegalArgumentException("recusal administration must withdraw or expire it");
        authorizer.authorizeRecusalAdministration(context, id, nextStatus);
        return repository.transitionRecusal(context.tenantId(), id, expectedRevision, nextStatus);
    }

    private static void requireActor(GovernanceExecutionContext context, String subjectActor) {
        Objects.requireNonNull(context, "trusted execution context");
        if (!context.actor().value().equals(subjectActor))
            throw new SecurityException("participation declarations must be submitted by their subject actor");
    }
}
