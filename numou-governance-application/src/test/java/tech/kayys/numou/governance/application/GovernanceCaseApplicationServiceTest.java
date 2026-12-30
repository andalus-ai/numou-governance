package tech.kayys.numou.governance.application;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.governance.domain.*;
import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceCaseApplicationServiceTest {
    private final UUID caseId = UUID.randomUUID();
    private final UUID frameworkId = UUID.randomUUID();
    private final UUID mandateId = UUID.randomUUID();
    private final ActorRef actor = new ActorRef("person:operator");
    private final Instant now = Instant.parse("2026-12-29T00:00:00Z");

    @Test void approvedDecisionIsCommittedWithTypedSubjectOutboxEvent() {
        var repository = new InMemoryRepository();
        repository.governanceCase = governanceCase(GovernanceCase.Status.DELIBERATING, 2);
        repository.votes.add(new GovernanceVote(UUID.randomUUID(), caseId, actor,
                GovernanceVote.Choice.APPROVE, now));
        var service = new GovernanceCaseApplicationService(repository,
                new GovernanceDecisionEvaluator(), Clock.fixed(now, ZoneOffset.UTC));
        var authorityDecision = new AuthorityDecision(true, AuthorityDecision.Reason.AUTHORIZED,
                Set.of("APPROVE_CALCULATION"), mandateId, UUID.randomUUID());
        var authority = new GovernanceAuthorityEvidence(actor, frameworkId, mandateId,
                "SYIRKAH_CALCULATION_APPROVAL", "APPROVE_CALCULATION", authorityDecision);
        var subject = new SubjectRef("SYIRKAH_CALCULATION", "calculation-2026-001");

        var result = service.finalizeDecision(context(actor), caseId, UUID.randomUUID(),
                GovernanceDecision.Nature.APPROVAL, "APPROVE_CALCULATION", "Approved after review",
                1, new QuorumPolicy(1, 1, BigDecimal.ONE), Set.of(actor), authority, subject);

        assertEquals(DecisionEvaluation.Result.APPROVED, result.result());
        assertEquals(GovernanceCase.Status.CLOSED, repository.governanceCase.status());
        assertEquals(1, repository.recordedEvents.size());
        var event = repository.recordedEvents.getFirst();
        assertEquals("SYIRKAH_CALCULATION", event.subject().type());
        assertEquals("calculation-2026-001", event.subject().value());
        assertEquals(repository.decisions.getFirst().id(), event.decision().id());
        assertEquals(actor, event.recordedBy());
        assertEquals("corr-1", event.correlationId());
        assertEquals(UUID.nameUUIDFromBytes(
                ("numou-governance:decision-recorded:" + event.decision().id())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)), event.eventId());
    }

    @Test void noQuorumDoesNotCloseCaseOrPublishDecisionEvent() {
        var repository = new InMemoryRepository();
        repository.governanceCase = governanceCase(GovernanceCase.Status.DELIBERATING, 2);
        var service = new GovernanceCaseApplicationService(repository,
                new GovernanceDecisionEvaluator(), Clock.fixed(now, ZoneOffset.UTC));
        var authorityDecision = new AuthorityDecision(true, AuthorityDecision.Reason.AUTHORIZED,
                Set.of("APPROVE_CALCULATION"), mandateId, UUID.randomUUID());
        var authority = new GovernanceAuthorityEvidence(actor, frameworkId, mandateId,
                "SYIRKAH_CALCULATION_APPROVAL", "APPROVE_CALCULATION", authorityDecision);

        var result = service.finalizeDecision(context(actor), caseId, UUID.randomUUID(),
                GovernanceDecision.Nature.APPROVAL, "APPROVE_CALCULATION", "Awaiting quorum",
                1, new QuorumPolicy(1, 1, BigDecimal.ONE), Set.of(actor), authority,
                new SubjectRef("SYIRKAH_CALCULATION", "calculation-2026-001"));

        assertEquals(DecisionEvaluation.Result.NO_QUORUM, result.result());
        assertEquals(GovernanceCase.Status.DELIBERATING, repository.governanceCase.status());
        assertTrue(repository.decisions.isEmpty());
        assertTrue(repository.recordedEvents.isEmpty());
    }

    @Test void openingCaseRequiresTrustedActorToMatchOpener() {
        var repository = new InMemoryRepository();
        var service = service(repository);
        var context = context(actor);
        var wrongOpener = new GovernanceCase(caseId, frameworkId, mandateId, "GOV-01", "Budget",
                "BUDGET_APPROVAL", new ActorRef("person:someone-else"), now,
                GovernanceCase.Status.OPEN, 1);
        assertThrows(IllegalArgumentException.class, () -> service.openCase(context, wrongOpener));
        assertNull(repository.governanceCase);
    }

    @Test void ballotRequiresTrustedActorAndEligibleParticipation() {
        var repository = new InMemoryRepository();
        repository.governanceCase = governanceCase(GovernanceCase.Status.DELIBERATING, 2);
        var service = service(repository);
        var vote = new GovernanceVote(UUID.randomUUID(), caseId, actor,
                GovernanceVote.Choice.APPROVE, now);
        var eligible = new GovernanceParticipationEvidence(caseId, actor,
                new ParticipationDecision(true, ParticipationDecision.Reason.ELIGIBLE, null, null));
        service.recordVote(context(actor), vote, eligible);
        assertEquals(1, repository.votes.size());

        var ineligible = new GovernanceParticipationEvidence(caseId, new ActorRef("person:other"),
                new ParticipationDecision(false, ParticipationDecision.Reason.ACTIVE_CONFLICT, UUID.randomUUID(), null));
        var second = new GovernanceVote(UUID.randomUUID(), caseId, new ActorRef("person:other"),
                GovernanceVote.Choice.REJECT, now);
        assertThrows(IllegalArgumentException.class,
                () -> service.recordVote(context(new ActorRef("person:other")), second, ineligible));
        assertEquals(1, repository.votes.size());
    }

    @Test void ballotCannotBeSubmittedByAnotherActor() {
        var repository = new InMemoryRepository();
        repository.governanceCase = governanceCase(GovernanceCase.Status.DELIBERATING, 2);
        var service = service(repository);
        var vote = new GovernanceVote(UUID.randomUUID(), caseId, new ActorRef("person:other"),
                GovernanceVote.Choice.APPROVE, now);
        var eligible = new GovernanceParticipationEvidence(caseId, vote.voter(),
                new ParticipationDecision(true, ParticipationDecision.Reason.ELIGIBLE, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.recordVote(context(actor), vote, eligible));
        assertTrue(repository.votes.isEmpty());
    }

    private GovernanceCaseApplicationService service(InMemoryRepository repository) {
        return new GovernanceCaseApplicationService(repository, new GovernanceDecisionEvaluator());
    }

    private GovernanceExecutionContext context(ActorRef ref) {
        return new GovernanceExecutionContext("tenant-a", ref, "corr-1");
    }

    private GovernanceCase governanceCase(GovernanceCase.Status status, int revision) {
        return new GovernanceCase(caseId, frameworkId, mandateId, "GOV-01", "Budget",
                "SYIRKAH_CALCULATION_APPROVAL", actor, now, status, revision);
    }

    private static final class InMemoryRepository implements GovernanceCaseRepository {
        GovernanceCase governanceCase;
        final List<GovernanceVote> votes = new ArrayList<>();
        final List<GovernanceDecision> decisions = new ArrayList<>();
        final List<GovernanceDecisionRecorded> recordedEvents = new ArrayList<>();
        @Override public void createCase(String tenantId, GovernanceCase value) { governanceCase = value; }
        @Override public Optional<GovernanceCase> findCase(String tenantId, UUID id) {
            return governanceCase != null && governanceCase.id().equals(id) ? Optional.of(governanceCase) : Optional.empty();
        }
        @Override public Optional<GovernanceDeliberation> findDeliberation(String tenantId, UUID id) { return Optional.empty(); }
        @Override public List<GovernanceVote> findVotes(String tenantId, UUID id) { return List.copyOf(votes); }
        @Override public Optional<GovernanceDecision> findDecision(String tenantId, UUID id) {
            return decisions.stream().filter(value -> value.id().equals(id)).findFirst();
        }
        @Override public Optional<GovernanceResolution> findResolution(String tenantId, UUID id) { return Optional.empty(); }
        @Override public void beginDeliberation(String tenantId, int expected, GovernanceCase next,
                                                GovernanceDeliberation session) { governanceCase = next; }
        @Override public boolean recordVoteIfAbsent(String tenantId, GovernanceVote vote) {
            if (votes.stream().anyMatch(v -> v.caseId().equals(vote.caseId()) && v.voter().equals(vote.voter()))) return false;
            votes.add(vote);
            return true;
        }
        @Override public void finalizeCase(String tenantId, int expected, GovernanceCase closed,
                                           GovernanceDecision decision, GovernanceDecisionRecorded event) {
            governanceCase = closed;
            decisions.add(decision);
            recordedEvents.add(event);
        }
        @Override public void issueResolution(String tenantId, GovernanceResolution resolution) { }
    }
}
