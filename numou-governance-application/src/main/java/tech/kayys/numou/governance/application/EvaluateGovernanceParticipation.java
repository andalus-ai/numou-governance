package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ParticipationDecision;
import tech.kayys.numou.governance.domain.ParticipationEvaluator;
import tech.kayys.numou.governance.domain.SubjectRef;
import java.time.Instant;
import java.util.Objects;

/** Checks conflict/recusal barriers before an actor participates in a governance case. */
public final class EvaluateGovernanceParticipation {
    private final GovernanceParticipationRepository repository;
    private final ParticipationEvaluator evaluator;

    public EvaluateGovernanceParticipation(GovernanceParticipationRepository repository,
                                           ParticipationEvaluator evaluator) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    public ParticipationDecision execute(GovernanceExecutionContext context, String governanceCaseId,
                                         SubjectRef governedSubject, String decisionType, Instant at) {
        Objects.requireNonNull(context, "trusted execution context");
        Objects.requireNonNull(governanceCaseId, "governanceCaseId");
        var conflicts = repository.findConflicts(context.tenantId(), context.actor(),
                governanceCaseId, governedSubject);
        var recusals = repository.findRecusals(context.tenantId(), context.actor(),
                governanceCaseId, governedSubject);
        return evaluator.evaluate(context.actor(), governanceCaseId, governedSubject, decisionType,
                conflicts, recusals, at);
    }
}
