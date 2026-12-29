package tech.kayys.numou.governance.application;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.governance.domain.*;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceCaseApplicationServiceTest {
    private final UUID caseId = UUID.randomUUID();
    private final UUID frameworkId = UUID.randomUUID();
    private final UUID mandateId = UUID.randomUUID();
    private final ActorRef actor = new ActorRef("person:operator");
    private final Instant now = Instant.parse("2026-12-29T00:00:00Z");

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
                "BUDGET_APPROVAL", actor, now, status, revision);
    }

    private static final class InMemoryRepository implements GovernanceCaseRepository {
        GovernanceCase governanceCase;
        final List<GovernanceVote> votes = new ArrayList<>();
        @Override public void createCase(String tenantId, GovernanceCase value) { governanceCase = value; }
        @Override public Optional<GovernanceCase> findCase(String tenantId, UUID id) {
            return governanceCase != null && governanceCase.id().equals(id) ? Optional.of(governanceCase) : Optional.empty();
        }
        @Override public Optional<GovernanceDeliberation> findDeliberation(String tenantId, UUID id) { return Optional.empty(); }
        @Override public List<GovernanceVote> findVotes(String tenantId, UUID id) { return List.copyOf(votes); }
        @Override public Optional<GovernanceDecision> findDecision(String tenantId, UUID id) { return Optional.empty(); }
        @Override public Optional<GovernanceResolution> findResolution(String tenantId, UUID id) { return Optional.empty(); }
        @Override public void beginDeliberation(String tenantId, int expected, GovernanceCase next,
                                                GovernanceDeliberation session) { governanceCase = next; }
        @Override public boolean recordVoteIfAbsent(String tenantId, GovernanceVote vote) {
            if (votes.stream().anyMatch(v -> v.caseId().equals(vote.caseId()) && v.voter().equals(vote.voter()))) return false;
            votes.add(vote);
            return true;
        }
        @Override public void finalizeCase(String tenantId, int expected, GovernanceCase closed,
                                           GovernanceDecision decision) { governanceCase = closed; }
        @Override public void issueResolution(String tenantId, GovernanceResolution resolution) { }
    }
}
