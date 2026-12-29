package tech.kayys.numou.governance.adapter.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.postgresql.ds.PGSimpleDataSource;
import tech.kayys.numou.governance.domain.GovernanceBodyProfile;
import tech.kayys.numou.governance.domain.GovernanceDecision;
import tech.kayys.numou.governance.domain.QuorumPolicy;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers(disabledWithoutDocker = true)
class PostgresGovernanceBodyProfileRepositoryIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    private PostgresGovernanceBodyProfileRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        DataSource dataSource = dataSource();
        applyMigration(dataSource);
        repository = new PostgresGovernanceBodyProfileRepository(dataSource);
    }

    @Test
    void storesImmutableRevisionsAndScopesReadsByTenant() {
        UUID bodyId = UUID.randomUUID();
        UUID frameworkId = UUID.randomUUID();
        GovernanceBodyProfile first = profile(bodyId, frameworkId, 1, true);
        repository.appendRevision("tenant-a", first);

        assertEquals(first, repository.findActiveForBody("tenant-a", bodyId).orElseThrow());
        assertFalse(repository.findActiveForBody("tenant-b", bodyId).isPresent());

        GovernanceBodyProfile second = profile(bodyId, frameworkId, 2, true);
        repository.appendRevision("tenant-a", second);
        assertEquals(second, repository.findActiveForBody("tenant-a", bodyId).orElseThrow());

        assertThrows(PostgresGovernanceBodyProfileRepository.OptimisticProfileRevisionException.class,
                () -> repository.appendRevision("tenant-a", profile(bodyId, frameworkId, 4, true)));

        assertEquals(second, repository.findActiveForBody("tenant-a", bodyId).orElseThrow());
    }

    @Test
    void inactiveCurrentRevisionIsNotReturnedAsActive() {
        UUID bodyId = UUID.randomUUID();
        UUID frameworkId = UUID.randomUUID();
        repository.appendRevision("tenant-a", profile(bodyId, frameworkId, 1, true));
        repository.appendRevision("tenant-a", profile(bodyId, frameworkId, 2, false));

        assertFalse(repository.findActiveForBody("tenant-a", bodyId).isPresent());
    }

    private static GovernanceBodyProfile profile(UUID bodyId, UUID frameworkId,
            int revision, boolean active) {
        return new GovernanceBodyProfile(
                UUID.randomUUID(), frameworkId, bodyId,
                GovernanceBodyProfile.ProfileKind.BOARD,
                GovernanceBodyProfile.DecisionMode.VOTING,
                Set.of(GovernanceDecision.Nature.APPROVAL,
                        GovernanceDecision.Nature.REJECTION),
                new QuorumPolicy(5, 3, new BigDecimal("0.6000000")),
                true, true, revision, active);
    }

    private static DataSource dataSource() {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        return source;
    }

    private static void applyMigration(DataSource dataSource) throws IOException, java.sql.SQLException {
        String migration;
        try (InputStream input = PostgresGovernanceBodyProfileRepositoryIntegrationTest.class
                .getResourceAsStream("/db/migration/V1__governance_body_profile.sql")) {
            if (input == null) throw new IllegalStateException("governance profile migration not found");
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS governance CASCADE");
            for (String sql : migration.split(";")) {
                String command = sql.strip();
                if (!command.isEmpty()) statement.execute(command);
            }
        }
    }
}