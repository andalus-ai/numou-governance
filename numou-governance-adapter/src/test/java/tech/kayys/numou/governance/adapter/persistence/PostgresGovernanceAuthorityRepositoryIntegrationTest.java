package tech.kayys.numou.governance.adapter.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tech.kayys.numou.governance.domain.ActorRef;
import tech.kayys.numou.governance.domain.AuthorityAssignment;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class PostgresGovernanceAuthorityRepositoryIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    private DataSource dataSource;
    private PostgresGovernanceAuthorityRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = dataSource();
        applyMigrations(dataSource);
        repository = new PostgresGovernanceAuthorityRepository(dataSource);
    }

    @Test
    void readsFrameworkMandateAppointmentAndTenantIsolation() throws Exception {
        UUID frameworkId = UUID.randomUUID();
        UUID mandateId = UUID.randomUUID();
        UUID bodyId = UUID.randomUUID();
        UUID appointmentId = UUID.randomUUID();
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO governance.framework VALUES ('tenant-a','" + frameworkId
                    + "','venture','v-1','Venture governance',1,true,now())");
            s.execute("INSERT INTO governance.mandate VALUES ('tenant-a','" + mandateId + "','"
                    + frameworkId + "','" + bodyId + "','approve',ARRAY['APPROVE','REJECT'],TIMESTAMPTZ '"
                    + from + "',NULL,1,true)");
            s.execute("INSERT INTO governance.appointment VALUES ('tenant-a','" + appointmentId
                    + "','" + bodyId + "','person-1','chair',TIMESTAMPTZ '" + from + "',NULL,true)");
        }

        assertTrue(repository.findFramework("tenant-a", frameworkId).isPresent());
        assertTrue(repository.findMandate("tenant-a", mandateId).isPresent());
        assertEquals("chair", repository.findAppointment("tenant-a", appointmentId).orElseThrow().role());
        assertFalse(repository.findFramework("tenant-b", frameworkId).isPresent());
        assertFalse(repository.findMandate("tenant-b", mandateId).isPresent());
    }

    @Test
    void returnsActorAssignmentsAndAllDelegationAncestorsOnlyWithinFramework() throws Exception {
        UUID frameworkId = UUID.randomUUID();
        UUID otherFramework = UUID.randomUUID();
        UUID root = UUID.randomUUID();
        UUID delegated = UUID.randomUUID();
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO governance.framework VALUES "
                    + "('tenant-a','" + frameworkId + "','venture','v-2','Governance',1,true,now()),"
                    + "('tenant-a','" + otherFramework + "','venture','v-3','Other',1,true,now())");
            s.execute("INSERT INTO governance.authority_assignment VALUES "
                    + "('tenant-a','" + root + "','" + frameworkId + "','actor-root','approve',"
                    + "ARRAY['APPROVE'],TIMESTAMPTZ '" + from + "',NULL,NULL,true),"
                    + "('tenant-a','" + delegated + "','" + frameworkId + "','actor-delegate','approve',"
                    + "ARRAY['APPROVE'],TIMESTAMPTZ '" + from + "',NULL,'" + root + "',true),"
                    + "('tenant-a','" + UUID.randomUUID() + "','" + otherFramework + "','actor-delegate','approve',"
                    + "ARRAY['APPROVE'],TIMESTAMPTZ '" + from + "',NULL,NULL,true)");
        }

        List<AuthorityAssignment> assignments = repository.findAssignmentsForEvaluation(
                "tenant-a", frameworkId, new ActorRef("actor-delegate"));
        assertEquals(2, assignments.size());
        assertTrue(assignments.stream().anyMatch(a -> a.id().equals(root)));
        assertTrue(assignments.stream().anyMatch(a -> a.id().equals(delegated)));
        assertEquals(Set.of("APPROVE"), assignments.get(0).allowedOutcomes());
        assertTrue(repository.findAssignmentsForEvaluation(
                "tenant-b", frameworkId, new ActorRef("actor-delegate")).isEmpty());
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
                "/db/migration/V2__governance_authority_read_model.sql")) {
            String migration;
            try (InputStream input = PostgresGovernanceAuthorityRepositoryIntegrationTest.class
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