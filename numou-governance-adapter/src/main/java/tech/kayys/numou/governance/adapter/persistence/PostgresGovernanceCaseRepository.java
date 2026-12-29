package tech.kayys.numou.governance.adapter.persistence;

import tech.kayys.numou.governance.application.GovernanceCaseRepository;
import tech.kayys.numou.governance.domain.*;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Tenant-scoped PostgreSQL adapter for the governance case lifecycle.
 *
 * <p>Case/session transitions and case/decision finalization are single
 * transactions guarded by compare-and-set revisions. Ballots are protected
 * by a tenant/case/voter unique constraint and an insert conditioned on the
 * case still being in deliberation.</p>
 */
public final class PostgresGovernanceCaseRepository implements GovernanceCaseRepository {

    private static final String INSERT_CASE = """
            INSERT INTO governance.governance_case
                (tenant_id, case_id, framework_id, mandate_id, case_number, title,
                 decision_type, opened_by, opened_at, status, revision)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String FIND_CASE = """
            SELECT case_id, framework_id, mandate_id, case_number, title, decision_type,
                   opened_by, opened_at, status, revision
              FROM governance.governance_case
             WHERE tenant_id = ? AND case_id = ?
            """;
    private static final String FIND_DELIBERATION = """
            SELECT deliberation_id, case_id, body_id, session_reference, started_at,
                   ended_at, chair, status, revision
              FROM governance.deliberation
             WHERE tenant_id = ? AND deliberation_id = ?
            """;
    private static final String FIND_VOTES = """
            SELECT vote_id, case_id, voter, choice, cast_at
              FROM governance.governance_vote
             WHERE tenant_id = ? AND case_id = ?
             ORDER BY cast_at, vote_id
            """;
    private static final String FIND_DECISION = """
            SELECT decision_id, case_id, framework_id, mandate_id, nature, result,
                   outcome_code, rationale, decided_at, revision,
                   supersedes_decision_id, supersession_reason
              FROM governance.governance_decision
             WHERE tenant_id = ? AND decision_id = ?
            """;
    private static final String FIND_RESOLUTION = """
            SELECT resolution_id, decision_id, resolution_number, title, operative_text,
                   issued_at, effective_at
              FROM governance.governance_resolution
             WHERE tenant_id = ? AND resolution_id = ?
            """;
    private static final String ADVANCE_TO_DELIBERATION = """
            UPDATE governance.governance_case
               SET status = 'DELIBERATING', revision = ?, updated_at = now()
             WHERE tenant_id = ? AND case_id = ?
               AND status = 'OPEN' AND revision = ?
            """;
    private static final String INSERT_DELIBERATION = """
            INSERT INTO governance.deliberation
                (tenant_id, deliberation_id, case_id, body_id, session_reference,
                 started_at, ended_at, chair, status, revision)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_VOTE = """
            WITH eligible_case AS (
                SELECT c.case_id
                  FROM governance.governance_case c
                 WHERE c.tenant_id = ? AND c.case_id = ? AND c.status = 'DELIBERATING'
                 FOR UPDATE
            )
            INSERT INTO governance.governance_vote
                (tenant_id, vote_id, case_id, voter, choice, cast_at)
            SELECT ?, ?, eligible_case.case_id, ?, ?, ?
              FROM eligible_case
            ON CONFLICT (tenant_id, case_id, voter) DO NOTHING
            """;
    private static final String ADVANCE_TO_CLOSED = """
            UPDATE governance.governance_case
               SET status = 'CLOSED', revision = ?, updated_at = now()
             WHERE tenant_id = ? AND case_id = ?
               AND status = 'DELIBERATING' AND revision = ?
            """;
    private static final String CLOSE_OPEN_DELIBERATION = """
            UPDATE governance.deliberation
               SET status = 'CLOSED', ended_at = ?, revision = revision + 1
             WHERE tenant_id = ? AND case_id = ? AND status = 'OPEN'
               AND started_at <= ?
            """;
    private static final String INSERT_DECISION = """
            INSERT INTO governance.governance_decision
                (tenant_id, decision_id, case_id, framework_id, mandate_id, nature,
                 result, outcome_code, rationale, decided_at, revision,
                 supersedes_decision_id, supersession_reason)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_RESOLUTION = """
            INSERT INTO governance.governance_resolution
                (tenant_id, resolution_id, decision_id, resolution_number, title,
                 operative_text, issued_at, effective_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final DataSource dataSource;

    public PostgresGovernanceCaseRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public void createCase(String tenantId, GovernanceCase value) {
        requireTenant(tenantId);
        Objects.requireNonNull(value, "governanceCase");
        if (value.status() != GovernanceCase.Status.OPEN || value.revision() != 1) {
            throw new IllegalArgumentException("new governance cases must start OPEN at revision 1");
        }
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(INSERT_CASE)) {
            s.setString(1, tenantId);
            s.setObject(2, value.id());
            s.setObject(3, value.frameworkId());
            s.setObject(4, value.mandateId());
            s.setString(5, value.caseNumber());
            s.setString(6, value.title());
            s.setString(7, value.decisionType());
            s.setString(8, value.openedBy().value());
            s.setTimestamp(9, Timestamp.from(value.openedAt()));
            s.setString(10, value.status().name());
            s.setInt(11, value.revision());
            s.executeUpdate();
        } catch (SQLException e) {
            throw persistenceFailure("create governance case", tenantId, value.id(), e);
        }
    }

    @Override
    public Optional<GovernanceCase> findCase(String tenantId, UUID caseId) {
        requireTenant(tenantId);
        Objects.requireNonNull(caseId, "caseId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_CASE)) {
            s.setString(1, tenantId);
            s.setObject(2, caseId);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? Optional.of(mapCase(r)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw persistenceFailure("load governance case", tenantId, caseId, e);
        }
    }

    @Override
    public Optional<GovernanceDeliberation> findDeliberation(String tenantId, UUID deliberationId) {
        requireTenant(tenantId);
        Objects.requireNonNull(deliberationId, "deliberationId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_DELIBERATION)) {
            s.setString(1, tenantId);
            s.setObject(2, deliberationId);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? Optional.of(mapDeliberation(r)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw persistenceFailure("load governance deliberation", tenantId, deliberationId, e);
        }
    }

    @Override
    public List<GovernanceVote> findVotes(String tenantId, UUID caseId) {
        requireTenant(tenantId);
        Objects.requireNonNull(caseId, "caseId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_VOTES)) {
            s.setString(1, tenantId);
            s.setObject(2, caseId);
            try (ResultSet r = s.executeQuery()) {
                List<GovernanceVote> values = new ArrayList<>();
                while (r.next()) values.add(mapVote(r));
                return List.copyOf(values);
            }
        } catch (SQLException e) {
            throw persistenceFailure("load governance ballots", tenantId, caseId, e);
        }
    }

    @Override
    public Optional<GovernanceDecision> findDecision(String tenantId, UUID decisionId) {
        requireTenant(tenantId);
        Objects.requireNonNull(decisionId, "decisionId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_DECISION)) {
            s.setString(1, tenantId);
            s.setObject(2, decisionId);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? Optional.of(mapDecision(r)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw persistenceFailure("load governance decision", tenantId, decisionId, e);
        }
    }

    @Override
    public Optional<GovernanceResolution> findResolution(String tenantId, UUID resolutionId) {
        requireTenant(tenantId);
        Objects.requireNonNull(resolutionId, "resolutionId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_RESOLUTION)) {
            s.setString(1, tenantId);
            s.setObject(2, resolutionId);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? Optional.of(mapResolution(r)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw persistenceFailure("load governance resolution", tenantId, resolutionId, e);
        }
    }

    @Override
    public void beginDeliberation(String tenantId, int expectedCaseRevision,
                                  GovernanceCase deliberatingCase, GovernanceDeliberation session) {
        requireTenant(tenantId);
        Objects.requireNonNull(deliberatingCase, "deliberatingCase");
        Objects.requireNonNull(session, "session");
        if (deliberatingCase.status() != GovernanceCase.Status.DELIBERATING
                || deliberatingCase.revision() != expectedCaseRevision + 1
                || !deliberatingCase.id().equals(session.caseId())
                || session.status() != GovernanceDeliberation.Status.OPEN
                || session.revision() != 1) {
            throw new IllegalArgumentException("invalid case/session deliberation transition");
        }
        inTransaction(c -> {
            try (PreparedStatement update = c.prepareStatement(ADVANCE_TO_DELIBERATION)) {
                update.setInt(1, deliberatingCase.revision());
                update.setString(2, tenantId);
                update.setObject(3, deliberatingCase.id());
                update.setInt(4, expectedCaseRevision);
                if (update.executeUpdate() != 1) {
                    throw new OptimisticCaseRevisionException(tenantId, deliberatingCase.id(), expectedCaseRevision);
                }
            }
            insertDeliberation(c, tenantId, session);
            return null;
        });
    }

    @Override
    public boolean recordVoteIfAbsent(String tenantId, GovernanceVote vote) {
        requireTenant(tenantId);
        Objects.requireNonNull(vote, "vote");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(INSERT_VOTE)) {
            s.setString(1, tenantId);
            s.setObject(2, vote.caseId());
            s.setString(3, tenantId);
            s.setObject(4, vote.id());
            s.setString(5, vote.voter().value());
            s.setString(6, vote.choice().name());
            s.setTimestamp(7, Timestamp.from(vote.castAt()));
            return s.executeUpdate() == 1;
        } catch (SQLException e) {
            throw persistenceFailure("record governance ballot", tenantId, vote.id(), e);
        }
    }

    @Override
    public void finalizeCase(String tenantId, int expectedCaseRevision,
                             GovernanceCase closedCase, GovernanceDecision decision) {
        requireTenant(tenantId);
        Objects.requireNonNull(closedCase, "closedCase");
        Objects.requireNonNull(decision, "decision");
        if (closedCase.status() != GovernanceCase.Status.CLOSED
                || closedCase.revision() != expectedCaseRevision + 1
                || !closedCase.id().equals(decision.caseId())
                || !closedCase.frameworkId().equals(decision.frameworkId())
                || !closedCase.mandateId().equals(decision.mandateId())) {
            throw new IllegalArgumentException("invalid case/decision finalization transition");
        }
        inTransaction(c -> {
            try (PreparedStatement update = c.prepareStatement(ADVANCE_TO_CLOSED)) {
                update.setInt(1, closedCase.revision());
                update.setString(2, tenantId);
                update.setObject(3, closedCase.id());
                update.setInt(4, expectedCaseRevision);
                if (update.executeUpdate() != 1) {
                    throw new OptimisticCaseRevisionException(tenantId, closedCase.id(), expectedCaseRevision);
                }
            }
            try (PreparedStatement closeSession = c.prepareStatement(CLOSE_OPEN_DELIBERATION)) {
                closeSession.setTimestamp(1, Timestamp.from(decision.decidedAt()));
                closeSession.setString(2, tenantId);
                closeSession.setObject(3, closedCase.id());
                closeSession.setTimestamp(4, Timestamp.from(decision.decidedAt()));
                if (closeSession.executeUpdate() != 1) {
                    throw new IllegalStateException("finalization requires exactly one active deliberation session");
                }
            }
            insertDecision(c, tenantId, decision);
            return null;
        });
    }

    @Override
    public void issueResolution(String tenantId, GovernanceResolution resolution) {
        requireTenant(tenantId);
        Objects.requireNonNull(resolution, "resolution");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(INSERT_RESOLUTION)) {
            s.setString(1, tenantId);
            s.setObject(2, resolution.id());
            s.setObject(3, resolution.decisionId());
            s.setString(4, resolution.resolutionNumber());
            s.setString(5, resolution.title());
            s.setString(6, resolution.operativeText());
            s.setTimestamp(7, Timestamp.from(resolution.issuedAt()));
            s.setTimestamp(8, Timestamp.from(resolution.effectiveAt()));
            s.executeUpdate();
        } catch (SQLException e) {
            throw persistenceFailure("issue governance resolution", tenantId, resolution.id(), e);
        }
    }

    private static void insertDeliberation(Connection c, String tenantId,
                                           GovernanceDeliberation session) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(INSERT_DELIBERATION)) {
            s.setString(1, tenantId);
            s.setObject(2, session.id());
            s.setObject(3, session.caseId());
            s.setObject(4, session.bodyId());
            s.setString(5, session.sessionReference());
            s.setTimestamp(6, Timestamp.from(session.startedAt()));
            if (session.endedAt() == null) s.setNull(7, java.sql.Types.TIMESTAMP_WITH_TIMEZONE);
            else s.setTimestamp(7, Timestamp.from(session.endedAt()));
            s.setString(8, session.chair().value());
            s.setString(9, session.status().name());
            s.setInt(10, session.revision());
            s.executeUpdate();
        }
    }

    private static void insertDecision(Connection c, String tenantId,
                                       GovernanceDecision decision) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(INSERT_DECISION)) {
            s.setString(1, tenantId);
            s.setObject(2, decision.id());
            s.setObject(3, decision.caseId());
            s.setObject(4, decision.frameworkId());
            s.setObject(5, decision.mandateId());
            s.setString(6, decision.nature().name());
            s.setString(7, decision.result().name());
            s.setString(8, decision.outcomeCode());
            s.setString(9, decision.rationale());
            s.setTimestamp(10, Timestamp.from(decision.decidedAt()));
            s.setInt(11, decision.revision());
            if (decision.supersedesDecisionId() == null) {
                s.setNull(12, java.sql.Types.OTHER);
                s.setNull(13, java.sql.Types.VARCHAR);
            } else {
                s.setObject(12, decision.supersedesDecisionId());
                s.setString(13, decision.supersessionReason());
            }
            s.executeUpdate();
        }
    }

    private <T> T inTransaction(SqlWork<T> work) {
        try (Connection c = dataSource.getConnection()) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                try {
                    c.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            } finally {
                c.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to persist governance case transition", e);
        }
    }

    private static GovernanceCase mapCase(ResultSet r) throws SQLException {
        return new GovernanceCase(r.getObject("case_id", UUID.class),
                r.getObject("framework_id", UUID.class), r.getObject("mandate_id", UUID.class),
                r.getString("case_number"), r.getString("title"), r.getString("decision_type"),
                new ActorRef(r.getString("opened_by")), r.getTimestamp("opened_at").toInstant(),
                GovernanceCase.Status.valueOf(r.getString("status")), r.getInt("revision"));
    }

    private static GovernanceDeliberation mapDeliberation(ResultSet r) throws SQLException {
        return new GovernanceDeliberation(r.getObject("deliberation_id", UUID.class),
                r.getObject("case_id", UUID.class), r.getObject("body_id", UUID.class),
                r.getString("session_reference"), r.getTimestamp("started_at").toInstant(),
                instantOrNull(r, "ended_at"), new ActorRef(r.getString("chair")),
                GovernanceDeliberation.Status.valueOf(r.getString("status")), r.getInt("revision"));
    }

    private static GovernanceVote mapVote(ResultSet r) throws SQLException {
        return new GovernanceVote(r.getObject("vote_id", UUID.class),
                r.getObject("case_id", UUID.class), new ActorRef(r.getString("voter")),
                GovernanceVote.Choice.valueOf(r.getString("choice")),
                r.getTimestamp("cast_at").toInstant());
    }

    private static GovernanceDecision mapDecision(ResultSet r) throws SQLException {
        return new GovernanceDecision(r.getObject("decision_id", UUID.class),
                r.getObject("case_id", UUID.class), r.getObject("framework_id", UUID.class),
                r.getObject("mandate_id", UUID.class),
                GovernanceDecision.Nature.valueOf(r.getString("nature")),
                DecisionEvaluation.Result.valueOf(r.getString("result")),
                r.getString("outcome_code"), r.getString("rationale"),
                r.getTimestamp("decided_at").toInstant(), r.getInt("revision"),
                r.getObject("supersedes_decision_id", UUID.class), r.getString("supersession_reason"));
    }

    private static GovernanceResolution mapResolution(ResultSet r) throws SQLException {
        return new GovernanceResolution(r.getObject("resolution_id", UUID.class),
                r.getObject("decision_id", UUID.class), r.getString("resolution_number"),
                r.getString("title"), r.getString("operative_text"),
                r.getTimestamp("issued_at").toInstant(), r.getTimestamp("effective_at").toInstant());
    }

    private static java.time.Instant instantOrNull(ResultSet r, String column) throws SQLException {
        Timestamp value = r.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
    }

    private static IllegalStateException persistenceFailure(String operation, String tenantId,
                                                             UUID id, SQLException cause) {
        return new IllegalStateException("Unable to " + operation + " " + id
                + " in tenant " + tenantId, cause);
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    public static final class OptimisticCaseRevisionException extends RuntimeException {
        public OptimisticCaseRevisionException(String tenantId, UUID caseId, int expectedRevision) {
            super("Stale governance case revision for tenant " + tenantId + ", case " + caseId
                    + "; expected current revision " + expectedRevision);
        }
    }
}
