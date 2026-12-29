package tech.kayys.numou.governance.adapter.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tech.kayys.numou.governance.domain.ActorRef;
import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.ParticipationEvaluator;
import tech.kayys.numou.governance.domain.ParticipationDecision;
import tech.kayys.numou.governance.domain.Recusal;
import tech.kayys.numou.governance.domain.SubjectRef;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class PostgresGovernanceParticipationRepositoryIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    private DataSource dataSource;
    private PostgresGovernanceParticipationRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = dataSource();
        applyMigrations(dataSource);
        repository = new PostgresGovernanceParticipationRepository(dataSource);
    }

    @Test
    void readsMatchingGlobalAndScopedConflictsAndPreservesStatusAndValidity() throws Exception {
        UUID global = UUID.randomUUID();
        UUID scoped = UUID.randomUUID();
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant until = Instant.parse("2027-01-01T00:00:00Z");
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO governance.conflict_of_interest VALUES "
                    + "('tenant-a','" + global + "','actor-1',NULL,NULL,NULL,NULL,'DECLARED',"
                    + "TIMESTAMPTZ '" + from + "',NULL,now()),"
                    + "('tenant-a','" + scoped + "','actor-1','venture','v-1','APPROVE','case-1',"
                    + "'RESOLVED',TIMESTAMPTZ '" + from + "',TIMESTAMPTZ '" + until + "',now()),"
                    + "('tenant-b','" + UUID.randomUUID() + "','actor-1',NULL,NULL,NULL,NULL,'CONFIRMED',"
                    + "TIMESTAMPTZ '" + from + "',NULL,now())");
        }

        List<ConflictOfInterest> conflicts = repository.findConflicts(
                "tenant-a", new ActorRef("actor-1"), "case-1", new SubjectRef("venture", "v-1"));
        assertEquals(2, conflicts.size());
        assertEquals(ConflictOfInterest.Status.RESOLVED,
                conflicts.stream().filter(c -> c.id().equals(scoped)).findFirst().orElseThrow().status());
        assertEquals(until, conflicts.stream().filter(c -> c.id().equals(scoped))
                .findFirst().orElseThrow().validUntil());
        assertEquals(1, repository.findConflicts(
                "tenant-a", new ActorRef("actor-1"), "other-case", new SubjectRef("venture", "v-1")).size());
        assertTrue(repository.findConflicts(
                "tenant-b", new ActorRef("actor-2"), "case-1", new SubjectRef("venture", "v-1")).isEmpty());
    }

    @Test
    void readsRecusalsAndDomainEvaluatorHonorsStatusAndScope() throws Exception {
        UUID active = UUID.randomUUID();
        UUID withdrawn = UUID.randomUUID();
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO governance.recusal VALUES "
                    + "('tenant-a','" + active + "','actor-1','case-1','venture','v-1','APPROVE',"
                    + "'Declared interest',TIMESTAMPTZ '" + from + "',NULL,'ACTIVE',now()),"
                    + "('tenant-a','" + withdrawn + "','actor-1',NULL,NULL,NULL,NULL,"
                    + "'Withdrawn restriction',TIMESTAMPTZ '" + from + "',NULL,'WITHDRAWN',now()),"
                    + "('tenant-b','" + UUID.randomUUID() + "','actor-1','case-1','venture','v-1','APPROVE',"
                    + "'Other tenant',TIMESTAMPTZ '" + from + "',NULL,'ACTIVE',now())");
        }

        var actor = new ActorRef("actor-1");
        var subject = new SubjectRef("venture", "v-1");
        List<Recusal> recusals = repository.findRecusals("tenant-a", actor, "case-1", subject);
        assertEquals(2, recusals.size());
        assertEquals(Recusal.Status.WITHDRAWN,
                recusals.stream().filter(r -> r.id().equals(withdrawn)).findFirst().orElseThrow().status());

        var blocked = new ParticipationEvaluator().evaluate(actor, "case-1", subject,
                "APPROVE", List.of(), recusals, Instant.parse("2026-06-01T00:00:00Z"));
        assertFalse(blocked.eligible());
        assertEquals(ParticipationDecision.Reason.ACTIVE_RECUSAL, blocked.reason());

        var otherCase = new ParticipationEvaluator().evaluate(actor, "case-2", subject,
                "APPROVE", List.of(), recusals, Instant.parse("2026-06-01T00:00:00Z"));
        assertTrue(otherCase.eligible());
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
                "/db/migration/V3__governance_participation_safeguards.sql")) {
            String migration;
            try (InputStream input = PostgresGovernanceParticipationRepositoryIntegrationTest.class
                    .getResourceAsStream(path)) {
                if (input == null) throw new IllegalStateException("migration not found: " + path);
                migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
                if (path.startsWith("/db/migration/V1")) {
                    s.execute("DROP SCHEMA IF EXISTS governance CASCADE");
                }
                for (String sql : migration.split(";")) {
                    String command = sql.strip();
                    if (!command.isEmpty()) s.execute(command);
                }
            }
        }
    }
}
