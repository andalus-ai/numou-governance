package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.*;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.time.Clock;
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
    private final Clock clock;

    public GovernanceCaseApplicationService(GovernanceCaseRepository repository,
                                            GovernanceDecisionEvaluator decisionEvaluator) {
        this(repository, decisionEvaluator, Clock.systemUTC());
    }

    public GovernanceCaseApplicationService(GovernanceCaseRepository repository,
                                            GovernanceDecisionEvaluator decisionEvaluator, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.decisionEvaluator = Objects.requireNonNull(decisionEvaluator, "decisionEvaluator");
        this.clock = Objects.requireNonNull(clock, "clock");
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
                                  GovernanceDeliberation session, GovernanceAuthorityEvidence authority) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(session, "session");
        GovernanceCase current = repository.findCase(context.tenantId(), caseId)
                .orElseThrow(() -> new IllegalArgumentException("governance case not found"));
        requireAuthority(context, authority, current, "BEGIN_DELIBERATION");
        if (!caseId.equals(session.caseId()))
            throw new IllegalArgumentException("deliberation session belongs to another case");
        if (session.status() != GovernanceDeliberation.Status.OPEN || session.revision() != 1)
            throw new IllegalArgumentException("new deliberation sessions must start OPEN at revision 1");
        GovernanceCase next = current.beginDeliberation();
        repository.beginDeliberation(context.tenantId(), current.revision(), next, session);
    }

    public void recordVote(GovernanceExecutionContext context, GovernanceVote vote,
                           GovernanceParticipationEvidence participation) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(vote, "vote");
        Objects.requireNonNull(participation, "participation");
        if (!context.actor().equals(vote.voter()))
            throw new IllegalArgumentException("ballot voter must match the trusted execution actor");
        if (!participation.actor().equals(context.actor()) || !participation.caseId().equals(vote.caseId()))
            throw new IllegalArgumentException("participation evidence is for another actor or case");
        if (!participation.decision().eligible())
            throw new IllegalArgumentException("actor is not eligible to participate: " + participation.decision().reason());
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
                                               GovernanceAuthorityEvidence authority) {
        return finalizeDecision(context, caseId, decisionId, nature, outcomeCode, rationale,
                decisionRevision, quorumPolicy, eligibleVoters, authority,
                new SubjectRef("GOVERNANCE_CASE", caseId.toString()));
    }

    /**
     * Finalizes a decision for an explicitly typed external subject. The
     * repository must atomically persist the case, decision and outbox event.
     */
    public DecisionEvaluation finalizeDecision(GovernanceExecutionContext context, UUID caseId,
                                               UUID decisionId, GovernanceDecision.Nature nature,
                                               String outcomeCode, String rationale, int decisionRevision,
                                               QuorumPolicy quorumPolicy, Set<ActorRef> eligibleVoters,
                                               GovernanceAuthorityEvidence authority, SubjectRef subject) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(nature, "nature");
        Objects.requireNonNull(outcomeCode, "outcomeCode");
        Objects.requireNonNull(rationale, "rationale");
        Objects.requireNonNull(quorumPolicy, "quorumPolicy");
        Objects.requireNonNull(eligibleVoters, "eligibleVoters");
        GovernanceCase current = repository.findCase(context.tenantId(), caseId)
                .orElseThrow(() -> new IllegalArgumentException("governance case not found"));
        requireAuthority(context, authority, current, outcomeCode);
        if (current.status() != GovernanceCase.Status.DELIBERATING)
            throw new IllegalStateException("only a deliberating case can be finalized");
        if (!current.mandateId().equals(authority.mandateId()))
            throw new IllegalArgumentException("authority mandate does not govern this case");

        List<GovernanceVote> votes = repository.findVotes(context.tenantId(), caseId);
        DecisionEvaluation evaluation = decisionEvaluator.evaluate(caseId, quorumPolicy, eligibleVoters, votes);
        if (evaluation.result() == DecisionEvaluation.Result.NO_QUORUM
                || evaluation.result() == DecisionEvaluation.Result.TIED) {
            return evaluation;
        }
        if (nature == GovernanceDecision.Nature.APPROVAL
                && evaluation.result() != DecisionEvaluation.Result.APPROVED)
            throw new IllegalArgumentException("approval decision requires an approved vote result");
        if (nature == GovernanceDecision.Nature.REJECTION
                && evaluation.result() != DecisionEvaluation.Result.REJECTED)
            throw new IllegalArgumentException("rejection decision requires a rejected vote result");
        GovernanceDecision decision = new GovernanceDecision(decisionId, current.id(), current.frameworkId(),
                current.mandateId(), nature, evaluation.result(), outcomeCode, rationale,
                clock.instant(), decisionRevision, null, null);
        GovernanceCase closed = current.close(decision.decidedAt());
        UUID eventId = UUID.nameUUIDFromBytes(
                ("numou-governance:decision-recorded:" + decision.id())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        GovernanceDecisionRecorded event = new GovernanceDecisionRecorded(
                eventId, context.tenantId(), subject, current.decisionType(), decision, context.actor(),
                decision.decidedAt(), context.correlationId());
        repository.finalizeCase(context.tenantId(), current.revision(), closed, decision, event);
        return evaluation;
    }

    public void issueResolution(GovernanceExecutionContext context, UUID decisionId, UUID resolutionId,
                                String resolutionNumber, String title, String operativeText,
                                java.time.Instant issuedAt, java.time.Instant effectiveAt,
                                GovernanceAuthorityEvidence authority) {
        Objects.requireNonNull(context, "context");
        GovernanceDecision decision = repository.findDecision(context.tenantId(), decisionId)
                .orElseThrow(() -> new IllegalArgumentException("governance decision not found"));
        GovernanceCase governanceCase = repository.findCase(context.tenantId(), decision.caseId())
                .orElseThrow(() -> new IllegalArgumentException("governance case not found"));
        requireAuthority(context, authority, governanceCase, "ISSUE_RESOLUTION");
        GovernanceResolution resolution = GovernanceResolution.issue(resolutionId, decision,
                resolutionNumber, title, operativeText, issuedAt, effectiveAt);
        repository.issueResolution(context.tenantId(), resolution);
    }

    private static void requireAuthority(GovernanceExecutionContext context,
                                         GovernanceAuthorityEvidence evidence,
                                         GovernanceCase governanceCase, String outcomeCode) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(evidence, "authority");
        if (!context.actor().equals(evidence.actor())
                || !governanceCase.frameworkId().equals(evidence.frameworkId())
                || !governanceCase.mandateId().equals(evidence.mandateId())
                || !governanceCase.decisionType().equals(evidence.decisionType())
                || !outcomeCode.equals(evidence.outcomeCode()))
            throw new IllegalArgumentException("authority evidence does not match actor, case or requested outcome");
    }
}
