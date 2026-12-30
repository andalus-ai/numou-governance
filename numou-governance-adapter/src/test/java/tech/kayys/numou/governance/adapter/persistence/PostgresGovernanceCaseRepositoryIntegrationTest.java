package tech.kayys.numou.governance.adapter.persistence;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tech.kayys.numou.governance.domain.*;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class PostgresGovernanceCaseRepositoryIntegrationTest {
    private static final String TENANT = "governance-tenant-a";
    private static final String OTHER_TENANT = "governance-tenant-b";
    private static final UUID FRAMEWORK = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID MANDATE = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final UUID BODY = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    private static DataSource admin;
    private static DataSource application;
    private PostgresGovernanceCaseRepository repository;

    @BeforeAll
    static void migrate() throws Exception {
        PGSimpleDataSource adminSource = new PGSimpleDataSource();
        adminSource.setURL(POSTGRES.getJdbcUrl());
        adminSource.setUser(POSTGRES.getUsername());
        adminSource.setPassword(POSTGRES.getPassword());
        admin = adminSource;

        for (String migration : List.of(
                "db/migration/V1__governance_body_profile.sql",
                "db/migration/V2__governance_authority_read_model.sql",
                "db/migration/V3__governance_participation_safeguards.sql",
                "db/migration/V4__governance_cases_decisions_outbox.sql")) {
            executeMigration(migration);
        }
        execute("CREATE ROLE governance_case_app LOGIN PASSWORD 'governance_case_app' NOSUPERUSER NOBYPASSRLS");
        execute("GRANT USAGE ON SCHEMA governance TO governance_case_app");
        execute("GRANT SELECT ON governance.mandate TO governance_case_app");
        execute("GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA governance TO governance_case_app");

        PGSimpleDataSource appSource = new PGSimpleDataSource();
        appSource.setURL(POSTGRES.getJdbcUrl());
        appSource.setUser("governance_case_app");
        appSource.setPassword("governance_case_app");
        application = appSource;
    }

    @BeforeEach
    void setUp() throws Exception {
        repository = new PostgresGovernanceCaseRepository(application);
        execute("DELETE FROM governance.governance_outbox");
        execute("DELETE FROM governance.governance_resolution");
        execute("DELETE FROM governance.governance_decision");
        execute("DELETE FROM governance.governance_vote");
        execute("DELETE FROM governance.governance_deliberation");
        execute("DELETE FROM governance.governance_case");
        execute("DELETE FROM governance.mandate");
        execute("DELETE FROM governance.framework");
        seedFrameworkAndMandate(TENANT, FRAMEWORK, MANDATE);
        seedFrameworkAndMandate(OTHER_TENANT,
                UUID.fromString("10000000-0000-0000-0000-000000000002"),
                UUID.fromString("20000000-0000-0000-0000-000000000002"));
    }

    @Test
    void persistsLifecycleDecisionAndOutboxAtomically() {
        var governanceCase = openCase("CASE-001");
        repository.createCase(TENANT, governanceCase);
        assertEquals(governanceCase, repository.findCase(TENANT, governanceCase.id()).orElseThrow());

        var deliberating = governanceCase.beginDeliberation();
        var session = new GovernanceDeliberation(UUID.randomUUID(), governanceCase.id(), BODY,
                "SESSION-001", NOW, null, new ActorRef("person:chair"),
                GovernanceDeliberation.Status.OPEN, 1);
        repository.beginDeliberation(TENANT, governanceCase.revision(), deliberating, session);
        assertEquals(session, repository.findDeliberation(TENANT, session.id()).orElseThrow());

        var vote = new GovernanceVote(UUID.randomUUID(), governanceCase.id(), new ActorRef("person:voter"),
                GovernanceVote.Choice.APPROVE, NOW.plusSeconds(10));
        assertTrue(repository.recordVoteIfAbsent(TENANT, vote));
        assertFalse(repository.recordVoteIfAbsent(TENANT, new GovernanceVote(
                UUID.randomUUID(), governanceCase.id(), vote.voter(),
                GovernanceVote.Choice.REJECT, NOW.plusSeconds(11))));
        assertEquals(List.of(vote), repository.findVotes(TENANT, governanceCase.id()));

        var decision = new GovernanceDecision(UUID.randomUUID(), governanceCase.id(), FRAMEWORK, MANDATE,
                GovernanceDecision.Nature.APPROVAL, DecisionEvaluation.Result.APPROVED,
                "APPROVE_CALCULATION", "Approved by the governance body", NOW.plusSeconds(20),
                1, null, null);
        var closed = deliberating.close(decision.decidedAt());
        var eventId = UUID.nameUUIDFromBytes(
                ("numou-governance:decision-recorded:" + decision.id()).getBytes(StandardCharsets.UTF_8));
        var event = new GovernanceDecisionRecorded(eventId, TENANT,
                new SubjectRef("SYIRKAH_CALCULATION", "calculation-001"),
                "SYIRKAH_CALCULATION_APPROVAL", decision, new ActorRef("person:chair"), decision.decidedAt(), "corr-001");

        repository.finalizeCase(TENANT, deliberating.revision(), closed, decision, event);

        assertEquals(GovernanceCase.Status.CLOSED,
                repository.findCase(TENANT, governanceCase.id()).orElseThrow().status());
        assertEquals(decision, repository.findDecision(TENANT, decision.id()).orElseThrow());
        assertEquals(1, count("governance.governance_outbox"));
        assertEquals("SYIRKAH_CALCULATION", scalarString(
                "SELECT subject_type FROM governance.governance_outbox WHERE tenant_id = '" + TENANT + "'"));
        assertEquals("SYIRKAH_CALCULATION_APPROVAL", scalarString(
                "SELECT decision_type FROM governance.governance_outbox WHERE tenant_id = '" + TENANT + "'"));
        assertEquals("calculation-001", scalarString(
                "SELECT subject_value FROM governance.governance_outbox WHERE tenant_id = '" + TENANT + "'"));
        assertTrue(scalarString(
                "SELECT payload->>'decisionId' FROM governance.governance_outbox WHERE tenant_id = '" + TENANT + "'")
                .equals(decision.id().toString()));
    }

    @Test
    void resolutionCanOnlyBeIssuedForApprovedBindingDecision() {
        var governanceCase = openCase("CASE-RESOLUTION");
        repository.createCase(TENANT, governanceCase);
        var deliberating = governanceCase.beginDeliberation();
        var session = new GovernanceDeliberation(UUID.randomUUID(), governanceCase.id(), BODY,
                "SESSION-RESOLUTION", NOW, null, new ActorRef("person:chair"),
                GovernanceDeliberation.Status.OPEN, 1);
        repository.beginDeliberation(TENANT, governanceCase.revision(), deliberating, session);
        var decision = new GovernanceDecision(UUID.randomUUID(), governanceCase.id(), FRAMEWORK, MANDATE,
                GovernanceDecision.Nature.BINDING_RESOLUTION, DecisionEvaluation.Result.APPROVED,
                "ADOPT_POLICY", "Adopted after deliberation", NOW.plusSeconds(30), 1, null, null);
        var closed = deliberating.close(decision.decidedAt());
        repository.finalizeCase(TENANT, deliberating.revision(), closed, decision,
                event(decision, "governance-case-resolution"));

        var resolution = GovernanceResolution.issue(UUID.randomUUID(), decision, "RES-001",
                "Approved policy", "The policy is adopted.", NOW.plusSeconds(40), NOW.plusSeconds(60));
        repository.issueResolution(TENANT, resolution);

        assertEquals(resolution, repository.findResolution(TENANT, resolution.id()).orElseThrow());
    }

    @Test
    void outboxFailureRollsBackCaseClosureAndDecisionInsert() throws Exception {
        var governanceCase = openCase("CASE-ROLLBACK");
        repository.createCase(TENANT, governanceCase);
        var deliberating = governanceCase.beginDeliberation();
        var session = new GovernanceDeliberation(UUID.randomUUID(), governanceCase.id(), BODY,
                "SESSION-ROLLBACK", NOW, null, new ActorRef("person:chair"),
                GovernanceDeliberation.Status.OPEN, 1);
        repository.beginDeliberation(TENANT, governanceCase.revision(), deliberating, session);

        execute("""
                CREATE OR REPLACE FUNCTION governance.reject_outbox_insert()
                RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    RAISE EXCEPTION 'forced outbox persistence failure';
                END;
                $$;
                """);
        execute("""
                CREATE TRIGGER reject_governance_outbox
                BEFORE INSERT ON governance.governance_outbox
                FOR EACH ROW EXECUTE FUNCTION governance.reject_outbox_insert()
                """);
        try {
            var decision = decision(governanceCase, "APPROVE_ROLLBACK");
            var closed = deliberating.close(decision.decidedAt());
            var event = event(decision, "calculation-rollback");
            assertThrows(PostgresGovernanceCaseRepository.GovernancePersistenceException.class,
                    () -> repository.finalizeCase(TENANT, deliberating.revision(), closed, decision, event));
            assertEquals(GovernanceCase.Status.DELIBERATING,
                    repository.findCase(TENANT, governanceCase.id()).orElseThrow().status());
            assertTrue(repository.findDecision(TENANT, decision.id()).isEmpty());
            assertEquals(0, count("governance.governance_outbox"));
        } finally {
            execute("DROP TRIGGER IF EXISTS reject_governance_outbox ON governance.governance_outbox");
            execute("DROP FUNCTION IF EXISTS governance.reject_outbox_insert()");
        }
    }

    @Test
    void tenantRowLevelSecurityHidesOtherTenantRows() throws Exception {
        var own = openCase("CASE-TENANT-A");
        var other = new GovernanceCase(UUID.randomUUID(),
                UUID.fromString("10000000-0000-0000-0000-000000000002"),
                UUID.fromString("20000000-0000-0000-0000-000000000002"),
                "CASE-TENANT-B", "Other tenant", "OTHER_DECISION",
                new ActorRef("person:other"), NOW, GovernanceCase.Status.OPEN, 1);
        repository.createCase(TENANT, own);
        repository.createCase(OTHER_TENANT, other);

        try (Connection connection = application.getConnection()) {
            connection.setAutoCommit(false);
            try (var scope = connection.prepareStatement("SELECT set_config('app.tenant_id', ?, true)")) {
                scope.setString(1, TENANT);
                scope.execute();
            }
            try (Statement statement = connection.createStatement();
                 ResultSet rows = statement.executeQuery("SELECT count(*) FROM governance.governance_case")) {
                rows.next();
                assertEquals(1, rows.getLong(1));
            }
            connection.rollback();
        }
    }

    private GovernanceCase openCase(String number) {
        return new GovernanceCase(UUID.randomUUID(), FRAMEWORK, MANDATE, number, "Calculation approval",
                "SYIRKAH_CALCULATION_APPROVAL", new ActorRef("person:operator"),
                NOW, GovernanceCase.Status.OPEN, 1);
    }

    private GovernanceDecision decision(GovernanceCase governanceCase, String outcome) {
        return new GovernanceDecision(UUID.randomUUID(), governanceCase.id(), FRAMEWORK, MANDATE,
                GovernanceDecision.Nature.APPROVAL, DecisionEvaluation.Result.APPROVED,
                outcome, "Approved after review", NOW.plusSeconds(20), 1, null, null);
    }

    private GovernanceDecisionRecorded event(GovernanceDecision decision, String calculationId) {
        UUID eventId = UUID.nameUUIDFromBytes(
                ("numou-governance:decision-recorded:" + decision.id()).getBytes(StandardCharsets.UTF_8));
        return new GovernanceDecisionRecorded(eventId, TENANT,
                new SubjectRef("SYIRKAH_CALCULATION", calculationId),
                "SYIRKAH_CALCULATION_APPROVAL", decision,
                new ActorRef("person:chair"), decision.decidedAt(), "corr-rollback");
    }

    private static void seedFrameworkAndMandate(String tenant, UUID framework, UUID mandate) throws Exception {
        try (Connection connection = admin.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO governance.framework "
                    + "(tenant_id, framework_id, subject_type, subject_value, name, revision, active) VALUES "
                    + "('" + tenant + "', '" + framework + "', 'ORGANIZATION', 'org-1', 'Framework', 1, true)");
            statement.execute("INSERT INTO governance.mandate "
                    + "(tenant_id, mandate_id, framework_id, body_id, decision_type, allowed_outcomes, valid_from, revision, active) VALUES "
                    + "('" + tenant + "', '" + mandate + "', '" + framework + "', '" + BODY
                    + "', 'SYIRKAH_CALCULATION_APPROVAL', ARRAY['APPROVE_CALCULATION','REJECT_CALCULATION'], "
                    + "'2026-01-01T00:00:00Z', 1, true)");
        }
    }

    private static long count(String table) {
        try (Connection connection = admin.getConnection(); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT count(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static String scalarString(String sql) {
        try (Connection connection = admin.getConnection(); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            if (!rows.next()) throw new IllegalStateException("No scalar row");
            return rows.getString(1);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void executeMigration(String resource) throws Exception {
        try (var input = PostgresGovernanceCaseRepositoryIntegrationTest.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("Missing migration " + resource);
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            execute(sql);
        }
    }

    private static void execute(String sql) throws Exception {
        try (Connection connection = admin.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
