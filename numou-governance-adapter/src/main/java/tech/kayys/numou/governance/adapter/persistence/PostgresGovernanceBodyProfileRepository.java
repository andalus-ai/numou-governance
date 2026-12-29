package tech.kayys.numou.governance.adapter.persistence;

import tech.kayys.numou.governance.application.GovernanceBodyProfileRepository;
import tech.kayys.numou.governance.domain.GovernanceBodyProfile;
import tech.kayys.numou.governance.domain.GovernanceDecision;
import tech.kayys.numou.governance.domain.QuorumPolicy;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * PostgreSQL adapter for immutable governance body profile revisions.
 *
 * <p>The revision row is inserted once. A separate head pointer is advanced
 * with compare-and-set semantics, using revision - 1 as the expected version.
 * The adapter owns neither transaction coordination with unrelated aggregates
 * nor event publication; callers needing a larger unit of work must provide
 * that boundary at the composition root.</p>
 */
public final class PostgresGovernanceBodyProfileRepository
        implements GovernanceBodyProfileRepository {

    private static final String INSERT_REVISION = """
            INSERT INTO governance.body_profile_revision (
                tenant_id, profile_id, framework_id, body_id, profile_kind,
                decision_mode, permitted_decision_natures,
                quorum_minimum_eligible_voters, quorum_minimum_votes,
                quorum_minimum_affirmative_ratio, rationale_required,
                participation_clearance_required, revision, active
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_HEAD = """
            INSERT INTO governance.body_profile_head (tenant_id, body_id, current_revision)
            VALUES (?, ?, 1)
            """;

    private static final String ADVANCE_HEAD = """
            UPDATE governance.body_profile_head
               SET current_revision = ?, updated_at = now()
             WHERE tenant_id = ? AND body_id = ? AND current_revision = ?
            """;

    private static final String FIND_ACTIVE = """
            SELECT r.profile_id, r.framework_id, r.body_id, r.profile_kind,
                   r.decision_mode, r.permitted_decision_natures,
                   r.quorum_minimum_eligible_voters, r.quorum_minimum_votes,
                   r.quorum_minimum_affirmative_ratio, r.rationale_required,
                   r.participation_clearance_required, r.revision, r.active
              FROM governance.body_profile_head h
              JOIN governance.body_profile_revision r
                ON r.tenant_id = h.tenant_id
               AND r.body_id = h.body_id
               AND r.revision = h.current_revision
             WHERE h.tenant_id = ? AND h.body_id = ? AND r.active = true
            """;

    private final DataSource dataSource;

    public PostgresGovernanceBodyProfileRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public void appendRevision(String tenantId, GovernanceBodyProfile profile) {
        requireTenant(tenantId);
        Objects.requireNonNull(profile, "profile");
        if (profile.revision() < 1) {
            throw new IllegalArgumentException("profile revision must be positive");
        }

        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                insertRevision(connection, tenantId, profile);
                if (profile.revision() == 1) {
                    insertInitialHead(connection, tenantId, profile.bodyId());
                } else {
                    advanceHead(connection, tenantId, profile.bodyId(), profile.revision());
                }
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                rollback(connection, failure);
                throw failure;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("Unable to append governance body profile revision "
                    + profile.revision() + " for body " + profile.bodyId(), failure);
        }
    }

    @Override
    public Optional<GovernanceBodyProfile> findActiveForBody(String tenantId, UUID bodyId) {
        requireTenant(tenantId);
        Objects.requireNonNull(bodyId, "bodyId");
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_ACTIVE)) {
            statement.setString(1, tenantId);
            statement.setObject(2, bodyId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) return Optional.empty();
                return Optional.of(map(row));
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("Unable to load active governance body profile for body "
                    + bodyId, failure);
        }
    }

    private static void insertRevision(Connection connection, String tenantId,
            GovernanceBodyProfile profile) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_REVISION)) {
            statement.setString(1, tenantId);
            statement.setObject(2, profile.id());
            statement.setObject(3, profile.frameworkId());
            statement.setObject(4, profile.bodyId());
            statement.setString(5, profile.kind().name());
            statement.setString(6, profile.decisionMode().name());
            String[] natures = profile.permittedDecisionNatures().stream()
                    .map(Enum::name).sorted().toArray(String[]::new);
            Array sqlNatures = connection.createArrayOf("text", natures);
            try {
                statement.setArray(7, sqlNatures);
                QuorumPolicy quorum = profile.quorumPolicy();
                if (quorum == null) {
                    statement.setNull(8, Types.INTEGER);
                    statement.setNull(9, Types.INTEGER);
                    statement.setNull(10, Types.NUMERIC);
                } else {
                    statement.setInt(8, quorum.minimumEligibleVoters());
                    statement.setInt(9, quorum.minimumVotes());
                    statement.setBigDecimal(10, quorum.minimumAffirmativeRatio());
                }
                statement.setBoolean(11, profile.rationaleRequired());
                statement.setBoolean(12, profile.participationClearanceRequired());
                statement.setInt(13, profile.revision());
                statement.setBoolean(14, profile.active());
                statement.executeUpdate();
            } finally {
                sqlNatures.free();
            }
        }
    }

    private static void insertInitialHead(Connection connection, String tenantId, UUID bodyId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_HEAD)) {
            statement.setString(1, tenantId);
            statement.setObject(2, bodyId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Unable to create governance profile head");
            }
        }
    }

    private static void advanceHead(Connection connection, String tenantId, UUID bodyId,
            int nextRevision) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(ADVANCE_HEAD)) {
            statement.setInt(1, nextRevision);
            statement.setString(2, tenantId);
            statement.setObject(3, bodyId);
            statement.setInt(4, nextRevision - 1);
            if (statement.executeUpdate() != 1) {
                throw new OptimisticProfileRevisionException(tenantId, bodyId, nextRevision - 1);
            }
        }
    }

    private static GovernanceBodyProfile map(ResultSet row) throws SQLException {
        Array sqlNatures = row.getArray("permitted_decision_natures");
        Set<GovernanceDecision.Nature> natures;
        try {
            String[] values = (String[]) sqlNatures.getArray();
            natures = Arrays.stream(values).map(GovernanceDecision.Nature::valueOf)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(GovernanceDecision.Nature.class)));
        } finally {
            sqlNatures.free();
        }

        int minimumEligible = row.getInt("quorum_minimum_eligible_voters");
        boolean noQuorum = row.wasNull();
        QuorumPolicy quorum = noQuorum ? null : new QuorumPolicy(
                minimumEligible,
                row.getInt("quorum_minimum_votes"),
                row.getBigDecimal("quorum_minimum_affirmative_ratio"));

        return new GovernanceBodyProfile(
                row.getObject("profile_id", UUID.class),
                row.getObject("framework_id", UUID.class),
                row.getObject("body_id", UUID.class),
                GovernanceBodyProfile.ProfileKind.valueOf(row.getString("profile_kind")),
                GovernanceBodyProfile.DecisionMode.valueOf(row.getString("decision_mode")),
                natures, quorum,
                row.getBoolean("rationale_required"),
                row.getBoolean("participation_clearance_required"),
                row.getInt("revision"),
                row.getBoolean("active"));
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
    }

    private static void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }

    /** Signals a stale or skipped revision; the transaction has been rolled back. */
    public static final class OptimisticProfileRevisionException extends RuntimeException {
        public OptimisticProfileRevisionException(String tenantId, UUID bodyId, int expectedRevision) {
            super("Stale governance profile revision for tenant " + tenantId + ", body " + bodyId
                    + "; expected current revision " + expectedRevision);
        }
    }
}