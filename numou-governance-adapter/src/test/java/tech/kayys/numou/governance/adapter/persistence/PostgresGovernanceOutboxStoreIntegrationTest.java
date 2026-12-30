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
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class PostgresGovernanceOutboxStoreIntegrationTest {
    private static final String TENANT = "outbox-tenant";
    private static final UUID FRAMEWORK = UUID.fromString("51000000-0000-0000-0000-000000000001");
    private static final UUID MANDATE = UUID.fromString("52000000-0000-0000-0000-000000000001");
    private static final UUID BODY = UUID.fromString("53000000-0000-0000-0000-000000000001");
    private static final Instant NOW = Instant.parse("2026-12-31T00:00:00Z");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static DataSource admin;
    private static DataSource application;
    private PostgresGovernanceCaseRepository cases;
    private PostgresGovernanceOutboxStore outbox;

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
            try (var input = PostgresGovernanceOutboxStoreIntegrationTest.class.getClassLoader()
                    .getResourceAsStream(migration)) {
                if (input == null) throw new IllegalStateException("Missing migration " + migration);
                try (Connection connection = admin.getConnection(); Statement statement = connection.createStatement()) {
                    statement.execute(new String(input.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        }
        execute("CREATE ROLE governance_outbox_app LOGIN PASSWORD 'governance_outbox_app' NOSUPERUSER NOBYPASSRLS");
        execute("GRANT USAGE ON SCHEMA governance TO governance_outbox_app");
        execute("GRANT SELECT ON governance.mandate TO governance_outbox_app");
        execute("GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA governance TO governance_outbox_app");
        PGSimpleDataSource app = new PGSimpleDataSource();
        app.setURL(POSTGRES.getJdbcUrl());
        app.setUser("governance_outbox_app");
        app.setPassword("governance_outbox_app");
        application = app;
    }

    @BeforeEach
    void setUp() throws Exception {
        cases = new PostgresGovernanceCaseRepository(application);
        outbox = new PostgresGovernanceOutboxStore(application);
        execute("DELETE FROM governance.governance_outbox");
        execute("DELETE FROM governance.governance_resolution");
        execute("DELETE FROM governance.governance_decision");
        execute("DELETE FROM governance.governance_vote");
        execute("DELETE FROM governance.governance_deliberation");
        execute("DELETE FROM governance.governance_case");
        execute("DELETE FROM governance.mandate");
        execute("DELETE FROM governance.framework");
        try (Connection connection = admin.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO governance.framework "
                    + "(tenant_id, framework_id, subject_type, subject_value, name, revision, active) VALUES "
                    + "('" + TENANT + "', '" + FRAMEWORK + "', 'ORGANIZATION', 'org-1', 'Framework', 1, true)");
            statement.execute("INSERT INTO governance.mandate "
                    + "(tenant_id, mandate_id, framework_id, body_id, decision_type, allowed_outcomes, valid_from, revision, active) VALUES "
                    + "('" + TENANT + "', '" + MANDATE + "', '" + FRAMEWORK + "', '" + BODY
                    + "', 'SYIRKAH_CALCULATION_APPROVAL', ARRAY['APPROVE_CALCULATION'], "
                    + "'2026-01-01T00:00:00Z', 1, true)");
        }
    }

    @Test
    void claimsDueEventAndAcknowledgesOnlyWithCurrentLeaseToken() {
        UUID eventId = persistDecision("CALC-CLAIM");
        var leases = outbox.claimDue(TENANT, NOW, 10, "worker-a", Duration.ofSeconds(30));
        assertEquals(1, leases.size());
        var lease = leases.get(0);
        assertEquals(eventId, lease.message().eventId());
        assertEquals(1, lease.message().attempts());
        assertTrue(lease.message().payloadJson().contains("CALC-CLAIM"));
        assertTrue(outbox.markPublished(TENANT, eventId, lease.token(), NOW.plusSeconds(1)));
        assertFalse(outbox.markPublished(TENANT, eventId, lease.token(), NOW.plusSeconds(2)));
        assertTrue(outbox.claimDue(TENANT, NOW.plusSeconds(3), 10, "worker-b", Duration.ofSeconds(30)).isEmpty());
    }

    @Test
    void expiredLeaseCanBeReclaimedButOldWorkerIsFenced() {
        UUID eventId = persistDecision("CALC-LEASE");
        var first = outbox.claimDue(TENANT, NOW, 1, "worker-a", Duration.ofSeconds(10)).get(0);
        var second = outbox.claimDue(TENANT, NOW.plusSeconds(11), 1, "worker-b", Duration.ofSeconds(20)).get(0);

        assertNotEquals(first.token(), second.token());
        assertEquals(2, second.message().attempts());
        assertFalse(outbox.markPublished(TENANT, eventId, first.token(), NOW.plusSeconds(12)));
        assertTrue(outbox.markPublished(TENANT, eventId, second.token(), NOW.plusSeconds(13)));
    }

    @Test
    void concurrentClaimSkipsRowsAlreadyLockedByAnotherWorker() throws Exception {
        UUID eventId = persistDecision("CALC-SKIP-LOCKED");
        try (Connection blocker = admin.getConnection()) {
            blocker.setAutoCommit(false);
            try (var lock = blocker.prepareStatement("""
                    SELECT event_id FROM governance.governance_outbox
                    WHERE tenant_id = ? AND event_id = ? FOR UPDATE
                    """)) {
                lock.setString(1, TENANT);
                lock.setObject(2, eventId);
                try (var rows = lock.executeQuery()) { assertTrue(rows.next()); }
            }
            assertTrue(outbox.claimDue(TENANT, NOW, 10, "worker-contender",
                    Duration.ofSeconds(30)).isEmpty());
            blocker.rollback();
        }
        assertEquals(1, outbox.claimDue(TENANT, NOW, 10, "worker-after-lock",
                Duration.ofSeconds(30)).size());
    }

    @Test
    void retrySchedulingAndDeadLetterStateAreEnforced() {
        UUID eventId = persistDecision("CALC-RETRY");
        var first = outbox.claimDue(TENANT, NOW, 1, "worker-a", Duration.ofSeconds(10)).get(0);
        Instant retryAt = NOW.plusSeconds(5);
        assertTrue(outbox.markFailed(TENANT, eventId, first.token(), retryAt, "broker unavailable", false));
        assertTrue(outbox.claimDue(TENANT, NOW.plusSeconds(4), 1, "worker-b", Duration.ofSeconds(10)).isEmpty());

        var second = outbox.claimDue(TENANT, retryAt, 1, "worker-b", Duration.ofSeconds(10)).get(0);
        assertEquals(2, second.message().attempts());
        assertTrue(outbox.markFailed(TENANT, eventId, second.token(), retryAt.plusSeconds(30),
                "retry ceiling reached", true));
        assertTrue(outbox.claimDue(TENANT, retryAt.plusSeconds(31), 1, "worker-c", Duration.ofSeconds(10)).isEmpty());
    }

    private UUID persistDecision(String calculationId) {
        var governanceCase = new GovernanceCase(UUID.randomUUID(), FRAMEWORK, MANDATE,
                "CASE-" + calculationId, "Calculation approval", "SYIRKAH_CALCULATION_APPROVAL",
                new ActorRef("person:operator"), NOW, GovernanceCase.Status.OPEN, 1);
        cases.createCase(TENANT, governanceCase);
        var deliberating = governanceCase.beginDeliberation();
        var session = new GovernanceDeliberation(UUID.randomUUID(), governanceCase.id(), BODY,
                "SESSION-" + calculationId, NOW, null, new ActorRef("person:chair"),
                GovernanceDeliberation.Status.OPEN, 1);
        cases.beginDeliberation(TENANT, governanceCase.revision(), deliberating, session);
        var decision = new GovernanceDecision(UUID.randomUUID(), governanceCase.id(), FRAMEWORK, MANDATE,
                GovernanceDecision.Nature.APPROVAL, DecisionEvaluation.Result.APPROVED,
                "APPROVE_CALCULATION", "Approved after review", NOW.plusSeconds(1), 1, null, null);
        var eventId = UUID.nameUUIDFromBytes(("numou-governance:decision-recorded:" + decision.id())
                .getBytes(StandardCharsets.UTF_8));
        var event = new GovernanceDecisionRecorded(eventId, TENANT,
                new SubjectRef("SYIRKAH_CALCULATION", calculationId), "SYIRKAH_CALCULATION_APPROVAL",
                decision, new ActorRef("person:chair"), decision.decidedAt(), "corr-outbox");
        cases.finalizeCase(TENANT, deliberating.revision(), deliberating.close(decision.decidedAt()), decision, event);
        return eventId;
    }

    private static void execute(String sql) throws Exception {
        try (Connection connection = admin.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
