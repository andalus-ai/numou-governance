package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.*;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Application orchestration for governance cases.
 *
 * The host must perform Security authorization before invoking this service. The
 * supplied AuthorityDecision is the result of Governance authority evaluation;
 * ParticipationDecision must be evaluated for each voter and case before a ballot
 * is recorded. Neither result substitutes for Security authorization.
 */
public final class GovernanceCaseApplicationService {
    private final GovernanceCaseRepository repository;
    private final GovernanceDecisionEvaluator decisionEvaluator;

    public GovernanceCaseApplicationService(GovernanceCaseRepository repository,
                                            GovernanceDecisionEvaluator decisionEvaluator) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.decisionEvaluator = Objects.requireNonNull(decisionEvaluator, "decisionEvaluator");
    }

    public void openCase(GovernanceExecutionContext context, GovernanceCase governanceCase) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(governanceCase, "governanceCase");
        if (!context.actor().equals(governanceCase.openedBy()))
            throw new IllegalArgumentException("case opener must match the trusted execution actor");
        if (governanceCase.status() != GovernanceCase.Status.OPEN || governanceCase.revision() != 1)
            throw new IllegalArgumentException("new cases must start OPEN at revision 1");
        repository.createCase(context.tenantId(), governanceCase);
    }

    public void beginDeliberation(GovernanceExecutionContext context, UUID caseId,
                                  GovernanceDeliberation session, AuthorityDecision authority) {
        requireAuthority(context, authority, null);
        GovernanceCase current = repository.findCase(context.tenantId(), caseId)
                .orElseThrow(() -> new IllegalArgumentException("governance case not found"));
        if (!caseId.equals(session.caseId()))
            throw new IllegalArgumentException("deliberation session belongs to another case");
        if (!current.mandateId().equals(authority.mandateId()))
            throw new IllegalArgumentException("authority mandate does not govern this case");
        GovernanceCase next = current.beginDeliberation();
        repository.beginDeliberation(context.tenantId(), current.revision(), next, session);
    }

    public void recordVote(GovernanceExecutionContext context, GovernanceVote vote,
                           ParticipationDecision participation) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(vote, "vote");
        Objects.requireNonNull(participation, "participation");
        if (!context.actor().equals(vote.voter()))
            throw new IllegalArgumentException("ballot voter must match the trusted execution actor");
        if (!participation.eligible())
            throw new IllegalArgumentException("actor is not eligible to participate: " + participation.reason());
        GovernanceCase governanceCase = repository.findCase(context.tenantId(), vote.caseId())
                .orElseThrow(() -> new IllegalArgumentException("governance case not found"));
        if (governanceCase.status() != GovernanceCase.Status.DELIBERATING)
            throw new IllegalStateException("ballots can only be recorded during deliberation");
        if (!repository.recordVoteIfAbsent(context.tenantId(), vote))
            throw new IllegalStateException("participant has already cast a ballot for this case");
    }

    public DecisionEvaluation finalizeDecision(GovernanceExecutionContext context, UUID caseId,
                                               UUID decisionId, GovernanceDecision.Nature nature,
                                               String outcomeCode, String rationale, int decisionRevision,
                                               QuorumPolicy quorumPolicy, Set<ActorRef> eligibleVoters,
                                               AuthorityDecision authority) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(nature, "nature");
        Objects.requireNonNull(outcomeCode, "outcomeCode");
        Objects.requireNonNull(rationale, "rationale");
        Objects.requireNonNull(quorumPolicy, "quorumPolicy");
        Objects.requireNonNull(eligibleVoters, "eligibleVoters");
        requireAuthority(context, authority, outcomeCode);

        GovernanceCase current = repository.findCase(context.tenantId(), caseId)
                .orElseThrow(() -> new IllegalArgumentException("governance case not found"));
        if (current.status() != GovernanceCase.Status.DELIBERATING)
            throw new IllegalStateException("only a deliberating case can be finalized");
        if (!current.mandateId().equals(authority.mandateId()))
            throw new IllegalArgumentException("authority mandate does not govern this case");

        List<GovernanceVote> votes = repository.findVotes(context.tenantId(), caseId);
        DecisionEvaluation evaluation = decisionEvaluator.evaluate(caseId, quorumPolicy, eligibleVoters, votes);
        GovernanceDecision decision = new GovernanceDecision(decisionId, current.id(), current.frameworkId(),
                current.mandateId(), nature, evaluation.result(), outcomeCode, rationale,
                java.time.Instant.now(), decisionRevision, null, null);
        GovernanceCase closed = current.close(decision.decidedAt());
        repository.finalizeCase(context.tenantId(), current.revision(), closed, decision);
        return evaluation;
    }

    public void issueResolution(GovernanceExecutionContext context, UUID decisionId, UUID resolutionId,
                                String resolutionNumber, String title, String operativeText,
                                java.time.Instant issuedAt, java.time.Instant effectiveAt,
                                AuthorityDecision authority) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(authority, "authority");
        if (!authority.authorized()) throw new IllegalArgumentException("governance authority is required");
        GovernanceDecision decision = repository.findDecision(context.tenantId(), decisionId)
                .orElseThrow(() -> new IllegalArgumentException("governance decision not found"));
        if (!authority.mandateId().equals(decision.mandateId()))
            throw new IllegalArgumentException("authority mandate does not govern this decision");
        GovernanceResolution resolution = GovernanceResolution.issue(resolutionId, decision,
                resolutionNumber, title, operativeText, issuedAt, effectiveAt);
        repository.issueResolution(context.tenantId(), resolution);
    }

    private static void requireAuthority(GovernanceExecutionContext context,
                                         AuthorityDecision authority, String outcomeCode) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(authority, "authority");
        if (!authority.authorized()) throw new IllegalArgumentException("governance authority is required");
        if (outcomeCode != null && !authority.permittedOutcomes().contains(outcomeCode))
            throw new IllegalArgumentException("outcome is not permitted by the evaluated mandate");
    }
}
