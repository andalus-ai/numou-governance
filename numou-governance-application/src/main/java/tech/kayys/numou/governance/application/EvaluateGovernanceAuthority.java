package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.*;
import java.util.Objects;

/** Application use case; security authorization remains a separate host-enforced check. */
public final class EvaluateGovernanceAuthority {
    private final GovernanceAuthorityRepository repository;
    private final AuthorityEvaluator evaluator;

    public EvaluateGovernanceAuthority(GovernanceAuthorityRepository repository, AuthorityEvaluator evaluator) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    public AuthorityDecision execute(GovernanceExecutionContext context, AuthorityEvaluationRequest request) {
        Objects.requireNonNull(context, "trusted execution context");
        Objects.requireNonNull(request, "request");
        var framework = repository.findFramework(context.tenantId(), request.frameworkId()).orElse(null);
        var mandate = repository.findMandate(context.tenantId(), request.mandateId()).orElse(null);
        var appointment = repository.findAppointment(context.tenantId(), request.appointmentId()).orElse(null);
        var assignments = repository.findAssignmentsForEvaluation(context.tenantId(), request.frameworkId(), context.actor());
        return evaluator.evaluate(framework, mandate, appointment, assignments, context.actor(),
                request.decisionType(), request.requestedOutcome(), request.effectiveAt());
    }
}
