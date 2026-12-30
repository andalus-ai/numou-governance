package tech.kayys.numou.governance.adapter.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tech.kayys.numou.governance.domain.*;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class PostgresGovernanceCaseRepositoryIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    private DataSource dataSource;
    private PostgresGovernanceCaseRepository repository;
    private UUID frameworkId;
    private UUID mandateId;
    private UUID bodyId;
    private final Instant now = Instant.parse("2026-12-30T00:00:00Z");

    @BeforeEach
    void setUp() throws Exception {
        dataSource = dataSource();
        applyMigrations(dataSource);
        repository = new PostgresGovernanceCaseRepository(dataSource);
        frameworkId = UUID.randomUUID();
        mandateId = UUID.randomUUID();
        bodyId = UUID.randomUUID();
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO governance.framework VALUES ('tenant-a','" + frameworkId
                    + "','venture','venture-1','Venture governance',1,true,now())");
            s.execute("INSERT INTO governance.mandate VALUES ('tenant-a','" + mandateId + "','"
                    + frameworkId + "','" + bodyId + "','BUDGET_APPROVAL',ARRAY['APPROVE','REJECT'],"
                    + "TIMESTAMPTZ '" + now + "',NULL,1,true)");
        }
    }

    @Test
    void persistsCaseAndSessionAndEnforcesTenantIsolationAndOptimisticRevision() {
        GovernanceCase opened = openCase();
        repository.createCase("tenant-a", opened);
        assertEquals(opened, repository.findCase("tenant-a", opened.id()).orElseThrow());
        assertTrue(repository.findCase("tenant-b", opened.id()).isEmpty());

        GovernanceCase deliberating = opened.beginDeliberation();
        GovernanceDeliberation session = new GovernanceDeliberation(UUID.randomUUID(), opened.id(),
                bodyId, "SESSION-001", now.plusSeconds(60), null,
                new ActorRef("person:chair"), GovernanceDeliberation.Status.OPEN, 1);
        repository.beginDeliberation("tenant-a", opened.revision(), deliberating, session);

        assertEquals(deliberating, repository.findCase("tenant-a", opened.id()).orElseThrow());
        assertEquals(session, repository.findDeliberation("tenant-a", session.id()).orElseThrow());
        assertTrue(repository.findDeliberation("tenant-b", session.id()).isEmpty());

        assertThrows(PostgresGovernanceCaseRepository.OptimisticCaseRevisionException.class,
                () -> repository.beginDeliberation("tenant-a", opened.revision(), deliberating,
                        new GovernanceDeliberation(UUID.randomUUID(), opened.id(), bodyId,
                                "SESSION-STALE", now.plusSeconds(120), null,
                                new ActorRef("person:chair"), GovernanceDeliberation.Status.OPEN, 1)));
        assertEquals(deliberating, repository.findCase("tenant-a", opened.id()).orElseThrow());
    }

    @Test
    void recordsOneBallotPerVoterAndAtomicallyFinalizesCaseWithDecisionAndResolution() {
        GovernanceCase opened = openCase();
        repository.createCase("tenant-a", opened);
        GovernanceCase deliberating = opened.beginDeliberation();
        GovernanceDeliberation session = new GovernanceDeliberation(UUID.randomUUID(), opened.id(),
                bodyId, "SESSION-002", now.plusSeconds(60), null,
                new ActorRef("person:chair"), GovernanceDeliberation.Status.OPEN, 1);
        repository.beginDeliberation("tenant-a", opened.revision(), deliberating, session);

        ActorRef voter = new ActorRef("person:voter");
        GovernanceVote vote = new GovernanceVote(UUID.randomUUID(), opened.id(), voter,
                GovernanceVote.Choice.APPROVE, now.plusSeconds(120));
        assertTrue(repository.recordVoteIfAbsent("tenant-a", vote));
        assertFalse(repository.recordVoteIfAbsent("tenant-a", new GovernanceVote(
                UUID.randomUUID(), opened.id(), voter, GovernanceVote.Choice.REJECT, now.plusSeconds(180))));
        assertEquals(List.of(vote), repository.findVotes("tenant-a", opened.id()));
        assertTrue(repository.findVotes("tenant-b", opened.id()).isEmpty());

        GovernanceCase closed = deliberating.close(now.plusSeconds(300));
        GovernanceDecision decision = new GovernanceDecision(UUID.randomUUID(), opened.id(),
                frameworkId, mandateId, GovernanceDecision.Nature.BINDING_RESOLUTION,
                DecisionEvaluation.Result.APPROVED, "APPROVE", "Approved by the governing body",
                now.plusSeconds(300), 1, null, null);

        GovernanceCase staleClosed = new GovernanceCase(opened.id(), opened.frameworkId(),
                opened.mandateId(), opened.caseNumber(), opened.title(), opened.decisionType(),
                opened.openedBy(), opened.openedAt(), GovernanceCase.Status.CLOSED, opened.revision() + 1);
        GovernanceDecision staleDecision = new GovernanceDecision(UUID.randomUUID(), opened.id(),
                frameworkId, mandateId, GovernanceDecision.Nature.BINDING_RESOLUTION,
                DecisionEvaluation.Result.APPROVED, "APPROVE", "Stale finalization attempt",
                now.plusSeconds(300), 1, null, null);
        assertThrows(PostgresGovernanceCaseRepository.OptimisticCaseRevisionException.class,
                () -> repository.finalizeCase("tenant-a", opened.revision(), staleClosed, staleDecision));
        assertEquals(deliberating, repository.findCase("tenant-a", opened.id()).orElseThrow());
        assertTrue(repository.findDecision("tenant-a", staleDecision.id()).isEmpty());

        repository.finalizeCase("tenant-a", deliberating.revision(), closed, decision);
        assertEquals(closed, repository.findCase("tenant-a", opened.id()).orElseThrow());
        assertEquals(decision, repository.findDecision("tenant-a", decision.id()).orElseThrow());
        GovernanceDeliberation closedSession = repository.findDeliberation("tenant-a", session.id()).orElseThrow();
        assertEquals(GovernanceDeliberation.Status.CLOSED, closedSession.status());
        assertEquals(2, closedSession.revision());
        assertEquals(decision.decidedAt(), closedSession.endedAt());

        GovernanceResolution resolution = GovernanceResolution.issue(UUID.randomUUID(), decision,
                "RES-001", "Budget approval", "The budget is approved.", now.plusSeconds(360), now.plusSeconds(360));
        repository.issueResolution("tenant-a", resolution);
        assertEquals(resolution, repository.findResolution("tenant-a", resolution.id()).orElseThrow());
        assertTrue(repository.findResolution("tenant-b", resolution.id()).isEmpty());
    }

    private GovernanceCase openCase() {
        return new GovernanceCase(UUID.randomUUID(), frameworkId, mandateId, "GOV-" + UUID.randomUUID(),
                "Budget approval", "BUDGET_APPROVAL", new ActorRef("person:opener"),
                now, GovernanceCase.Status.OPEN, 1);
    }

    private static DataSource dataSource() {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        return source;
    }

    private static void applyMigrations(DataSource dataSource) throws Exception {
        for (String path : List.of(
                "/db/migration/V1__governance_body_profile.sql",
                "/db/migration/V2__governance_authority_read_model.sql",
                "/db/migration/V3__governance_participation_safeguards.sql",
                "/db/migration/V4__governance_case_lifecycle.sql")) {
            String migration;
            try (InputStream input = PostgresGovernanceCaseRepositoryIntegrationTest.class
                    .getResourceAsStream(path)) {
                if (input == null) throw new IllegalStateException("migration not found: " + path);
                migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
                if (path.startsWith("/db/migration/V1")) s.execute("DROP SCHEMA IF EXISTS governance CASCADE");
                for (String sql : migration.split(";")) {
                    String command = sql.strip();
                    if (!command.isEmpty()) s.execute(command);
                }
            }
        }
    }
}
