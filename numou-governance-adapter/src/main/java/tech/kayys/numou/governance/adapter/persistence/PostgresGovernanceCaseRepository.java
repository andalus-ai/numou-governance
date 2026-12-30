package tech.kayys.numou.governance.adapter.persistence;

import tech.kayys.numou.governance.application.GovernanceCaseRepository;
import tech.kayys.numou.governance.domain.*;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL adapter for governance case lifecycle, deliberation, ballots,
 * immutable decisions, resolutions and the transactional decision outbox.
 *
 * Tenant context is transaction-local and every query also has an explicit
 * tenant predicate. No method publishes directly to a message broker.
 */
public final class PostgresGovernanceCaseRepository implements GovernanceCaseRepository {
    private final DataSource dataSource;

    public PostgresGovernanceCaseRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public void createCase(String tenantId, GovernanceCase governanceCase) {
        requireTenant(tenantId);
        Objects.requireNonNull(governanceCase, "governanceCase");
        if (governanceCase.status() != GovernanceCase.Status.OPEN || governanceCase.revision() != 1)
            throw new IllegalArgumentException("new cases must start OPEN at revision 1");
        inTransaction(tenantId, connection -> {
            String sql = """
                    INSERT INTO governance.governance_case
                    (tenant_id, case_id, framework_id, mandate_id, case_number, title,
                     decision_type, opened_by, opened_at, status, revision)
                    SELECT ?, ?, ?, m.mandate_id, ?, ?, ?, ?, ?, ?, ?
                      FROM governance.mandate m
                     WHERE m.tenant_id = ? AND m.mandate_id = ? AND m.framework_id = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, tenantId);
                statement.setObject(2, governanceCase.id());
                statement.setObject(3, governanceCase.frameworkId());
                statement.setString(4, governanceCase.caseNumber());
                statement.setString(5, governanceCase.title());
                statement.setString(6, governanceCase.decisionType());
                statement.setString(7, governanceCase.openedBy().value());
                statement.setTimestamp(8, Timestamp.from(governanceCase.openedAt()));
                statement.setString(9, governanceCase.status().name());
                statement.setInt(10, governanceCase.revision());
                statement.setString(11, tenantId);
                statement.setObject(12, governanceCase.mandateId());
                statement.setObject(13, governanceCase.frameworkId());
                if (statement.executeUpdate() != 1)
                    throw new IllegalArgumentException("case mandate does not belong to the selected framework");
            }
            return null;
        });
    }

    @Override
    public Optional<GovernanceCase> findCase(String tenantId, UUID caseId) {
        requireTenant(tenantId);
        Objects.requireNonNull(caseId, "caseId");
        return inTransaction(tenantId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT case_id, framework_id, mandate_id, case_number, title, decision_type,
                           opened_by, opened_at, status, revision
                    FROM governance.governance_case
                    WHERE tenant_id = ? AND case_id = ?
                    """)) {
                statement.setString(1, tenantId);
                statement.setObject(2, caseId);
                try (ResultSet rows = statement.executeQuery()) {
                    return rows.next() ? Optional.of(readCase(rows)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Optional<GovernanceDeliberation> findDeliberation(String tenantId, UUID deliberationId) {
        requireTenant(tenantId);
        Objects.requireNonNull(deliberationId, "deliberationId");
        return inTransaction(tenantId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT deliberation_id, case_id, body_id, session_reference, started_at,
                           ended_at, chair, status, revision
                    FROM governance.governance_deliberation
                    WHERE tenant_id = ? AND deliberation_id = ?
                    """)) {
                statement.setString(1, tenantId);
                statement.setObject(2, deliberationId);
                try (ResultSet rows = statement.executeQuery()) {
                    return rows.next() ? Optional.of(readDeliberation(rows)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<GovernanceVote> findVotes(String tenantId, UUID caseId) {
        requireTenant(tenantId);
        Objects.requireNonNull(caseId, "caseId");
        return inTransaction(tenantId, connection -> {
            List<GovernanceVote> result = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT vote_id, case_id, voter, choice, cast_at
                    FROM governance.governance_vote
                    WHERE tenant_id = ? AND case_id = ?
                    ORDER BY cast_at, vote_id
                    """)) {
                statement.setString(1, tenantId);
                statement.setObject(2, caseId);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) result.add(readVote(rows));
                }
            }
            return List.copyOf(result);
        });
    }

    @Override
    public Optional<GovernanceDecision> findDecision(String tenantId, UUID decisionId) {
        requireTenant(tenantId);
        Objects.requireNonNull(decisionId, "decisionId");
        return inTransaction(tenantId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT decision_id, case_id, framework_id, mandate_id, nature, result,
                           outcome_code, rationale, decided_at, revision,
                           supersedes_decision_id, supersession_reason
                    FROM governance.governance_decision
                    WHERE tenant_id = ? AND decision_id = ?
                    """)) {
                statement.setString(1, tenantId);
                statement.setObject(2, decisionId);
                try (ResultSet rows = statement.executeQuery()) {
                    return rows.next() ? Optional.of(readDecision(rows)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Optional<GovernanceResolution> findResolution(String tenantId, UUID resolutionId) {
        requireTenant(tenantId);
        Objects.requireNonNull(resolutionId, "resolutionId");
        return inTransaction(tenantId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT resolution_id, decision_id, resolution_number, title,
                           operative_text, issued_at, effective_at
                    FROM governance.governance_resolution
                    WHERE tenant_id = ? AND resolution_id = ?
                    """)) {
                statement.setString(1, tenantId);
                statement.setObject(2, resolutionId);
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next()) return Optional.empty();
                    return Optional.of(new GovernanceResolution(
                            rows.getObject("resolution_id", UUID.class),
                            rows.getObject("decision_id", UUID.class),
                            rows.getString("resolution_number"), rows.getString("title"),
                            rows.getString("operative_text"), instant(rows, "issued_at"),
                            instant(rows, "effective_at")));
                }
            }
        });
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
                || session.revision() != 1)
            throw new IllegalArgumentException("invalid deliberation transition envelope");
        inTransaction(tenantId, connection -> {
            try (PreparedStatement update = connection.prepareStatement("""
                    UPDATE governance.governance_case
                       SET status = 'DELIBERATING', revision = ?
                     WHERE tenant_id = ? AND case_id = ? AND status = 'OPEN' AND revision = ?
                    """)) {
                update.setInt(1, deliberatingCase.revision());
                update.setString(2, tenantId);
                update.setObject(3, deliberatingCase.id());
                update.setInt(4, expectedCaseRevision);
                if (update.executeUpdate() != 1)
                    throw new ConcurrentGovernanceTransitionException("case was changed before deliberation began");
            }
            try (PreparedStatement insert = connection.prepareStatement("""
                    INSERT INTO governance.governance_deliberation
                    (tenant_id, deliberation_id, case_id, body_id, session_reference,
                     started_at, ended_at, chair, status, revision)
                    SELECT ?, ?, c.case_id, m.body_id, ?, ?, ?, ?, ?, ?
                    FROM governance.governance_case c
                    JOIN governance.mandate m
                      ON m.tenant_id = c.tenant_id AND m.mandate_id = c.mandate_id
                    WHERE c.tenant_id = ? AND c.case_id = ? AND m.body_id = ?
                    """)) {
                insert.setString(1, tenantId);
                insert.setObject(2, session.id());
                insert.setString(3, session.sessionReference());
                insert.setTimestamp(4, Timestamp.from(session.startedAt()));
                setInstant(insert, 5, session.endedAt());
                insert.setString(6, session.chair().value());
                insert.setString(7, session.status().name());
                insert.setInt(8, session.revision());
                insert.setString(9, tenantId);
                insert.setObject(10, session.caseId());
                insert.setObject(11, session.bodyId());
                if (insert.executeUpdate() != 1)
                    throw new IllegalArgumentException("deliberation body does not match the case mandate");
            }
            return null;
        });
    }

    @Override
    public boolean recordVoteIfAbsent(String tenantId, GovernanceVote vote) {
        requireTenant(tenantId);
        Objects.requireNonNull(vote, "vote");
        return inTransaction(tenantId, connection -> {
            try (PreparedStatement lock = connection.prepareStatement("""
                    SELECT status FROM governance.governance_case
                    WHERE tenant_id = ? AND case_id = ? FOR UPDATE
                    """)) {
                lock.setString(1, tenantId);
                lock.setObject(2, vote.caseId());
                try (ResultSet rows = lock.executeQuery()) {
                    if (!rows.next()) throw new IllegalArgumentException("governance case not found");
                    if (!GovernanceCase.Status.DELIBERATING.name().equals(rows.getString(1)))
                        throw new ConcurrentGovernanceTransitionException("case is no longer accepting ballots");
                }
            }
            try (PreparedStatement insert = connection.prepareStatement("""
                    INSERT INTO governance.governance_vote
                    (tenant_id, vote_id, case_id, voter, choice, cast_at)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT (tenant_id, case_id, voter) DO NOTHING
                    """)) {
                insert.setString(1, tenantId);
                insert.setObject(2, vote.id());
                insert.setObject(3, vote.caseId());
                insert.setString(4, vote.voter().value());
                insert.setString(5, vote.choice().name());
                insert.setTimestamp(6, Timestamp.from(vote.castAt()));
                return insert.executeUpdate() == 1;
            }
        });
    }

    @Override
    public void finalizeCase(String tenantId, int expectedCaseRevision,
                             GovernanceCase closedCase, GovernanceDecision decision,
                             GovernanceDecisionRecorded event) {
        requireTenant(tenantId);
        Objects.requireNonNull(closedCase, "closedCase");
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(event, "event");
        if (closedCase.status() != GovernanceCase.Status.CLOSED
                || closedCase.revision() != expectedCaseRevision + 1
                || !closedCase.id().equals(decision.caseId())
                || !closedCase.id().equals(event.decision().caseId())
                || !decision.equals(event.decision())
                || !tenantId.equals(event.tenantId())
                || !decision.frameworkId().equals(closedCase.frameworkId())
                || !decision.mandateId().equals(closedCase.mandateId()))
            throw new IllegalArgumentException("case, decision and outbox event do not form one transition");
        inTransaction(tenantId, connection -> {
            try (PreparedStatement update = connection.prepareStatement("""
                    UPDATE governance.governance_case
                       SET status = 'CLOSED', revision = ?
                     WHERE tenant_id = ? AND case_id = ?
                       AND status = 'DELIBERATING' AND revision = ?
                    """)) {
                update.setInt(1, closedCase.revision());
                update.setString(2, tenantId);
                update.setObject(3, closedCase.id());
                update.setInt(4, expectedCaseRevision);
                if (update.executeUpdate() != 1)
                    throw new ConcurrentGovernanceTransitionException("case was changed before decision finalization");
            }
            insertDecision(connection, tenantId, decision);
            insertOutbox(connection, event);
            return null;
        });
    }

    @Override
    public void issueResolution(String tenantId, GovernanceResolution resolution) {
        requireTenant(tenantId);
        Objects.requireNonNull(resolution, "resolution");
        inTransaction(tenantId, connection -> {
            try (PreparedStatement insert = connection.prepareStatement("""
                    INSERT INTO governance.governance_resolution
                    (tenant_id, resolution_id, decision_id, resolution_number, title,
                     operative_text, issued_at, effective_at)
                    SELECT ?, ?, d.decision_id, ?, ?, ?, ?, ?
                    FROM governance.governance_decision d
                    WHERE d.tenant_id = ? AND d.decision_id = ?
                      AND d.nature = 'BINDING_RESOLUTION' AND d.result = 'APPROVED'
                    """)) {
                insert.setString(1, tenantId);
                insert.setObject(2, resolution.id());
                insert.setString(3, resolution.resolutionNumber());
                insert.setString(4, resolution.title());
                insert.setString(5, resolution.operativeText());
                insert.setTimestamp(6, Timestamp.from(resolution.issuedAt()));
                insert.setTimestamp(7, Timestamp.from(resolution.effectiveAt()));
                insert.setString(8, tenantId);
                insert.setObject(9, resolution.decisionId());
                if (insert.executeUpdate() != 1)
                    throw new IllegalArgumentException("resolution requires an approved binding-resolution decision");
            }
            return null;
        });
    }

    private static void insertDecision(Connection connection, String tenantId,
                                       GovernanceDecision decision) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO governance.governance_decision
                (tenant_id, decision_id, case_id, framework_id, mandate_id, nature, result,
                 outcome_code, rationale, decided_at, revision, supersedes_decision_id, supersession_reason)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            insert.setString(1, tenantId);
            insert.setObject(2, decision.id());
            insert.setObject(3, decision.caseId());
            insert.setObject(4, decision.frameworkId());
            insert.setObject(5, decision.mandateId());
            insert.setString(6, decision.nature().name());
            insert.setString(7, decision.result().name());
            insert.setString(8, decision.outcomeCode());
            insert.setString(9, decision.rationale());
            insert.setTimestamp(10, Timestamp.from(decision.decidedAt()));
            insert.setInt(11, decision.revision());
            insert.setObject(12, decision.supersedesDecisionId());
            insert.setString(13, decision.supersessionReason());
            insert.executeUpdate();
        }
    }

    private static void insertOutbox(Connection connection,
                                     GovernanceDecisionRecorded event) throws SQLException {
        GovernanceDecision decision = event.decision();
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO governance.governance_outbox
                (tenant_id, event_id, decision_id, event_type, schema_version,
                 subject_type, subject_value, decision_type, occurred_at, payload)
                VALUES (?, ?, ?, 'GovernanceDecisionRecorded', 1, ?, ?, ?, ?,
                    jsonb_build_object(
                        'eventId', ?, 'tenantId', ?, 'subjectType', ?, 'subjectValue', ?, 'decisionType', ?,
                        'decisionId', ?, 'caseId', ?, 'frameworkId', ?, 'mandateId', ?,
                        'nature', ?, 'result', ?, 'outcomeCode', ?, 'rationale', ?,
                        'decidedAt', ?, 'decisionRevision', ?, 'supersedesDecisionId', ?,
                        'supersessionReason', ?, 'recordedBy', ?, 'occurredAt', ?, 'correlationId', ?
                    ))
                """)) {
            insert.setString(1, event.tenantId());
            insert.setObject(2, event.eventId());
            insert.setObject(3, decision.id());
            insert.setString(4, event.subject().type());
            insert.setString(5, event.subject().value());
            insert.setString(6, event.decisionType());
            insert.setTimestamp(7, Timestamp.from(event.occurredAt()));
            insert.setString(8, event.eventId().toString());
            insert.setString(9, event.tenantId());
            insert.setString(10, event.subject().type());
            insert.setString(11, event.subject().value());
            insert.setString(12, event.decisionType());
            insert.setString(13, decision.id().toString());
            insert.setString(14, decision.caseId().toString());
            insert.setString(15, decision.frameworkId().toString());
            insert.setString(16, decision.mandateId().toString());
            insert.setString(17, decision.nature().name());
            insert.setString(18, decision.result().name());
            insert.setString(19, decision.outcomeCode());
            insert.setString(20, decision.rationale());
            insert.setString(21, decision.decidedAt().toString());
            insert.setInt(22, decision.revision());
            insert.setString(23, decision.supersedesDecisionId() == null
                    ? null : decision.supersedesDecisionId().toString());
            insert.setString(24, decision.supersessionReason());
            insert.setString(25, event.recordedBy().value());
            insert.setString(26, event.occurredAt().toString());
            insert.setString(27, event.correlationId());
            insert.executeUpdate();
        }
    }

    private static GovernanceCase readCase(ResultSet rows) throws SQLException {
        return new GovernanceCase(rows.getObject("case_id", UUID.class),
                rows.getObject("framework_id", UUID.class), rows.getObject("mandate_id", UUID.class),
                rows.getString("case_number"), rows.getString("title"), rows.getString("decision_type"),
                new ActorRef(rows.getString("opened_by")), instant(rows, "opened_at"),
                GovernanceCase.Status.valueOf(rows.getString("status")), rows.getInt("revision"));
    }

    private static GovernanceDeliberation readDeliberation(ResultSet rows) throws SQLException {
        return new GovernanceDeliberation(rows.getObject("deliberation_id", UUID.class),
                rows.getObject("case_id", UUID.class), rows.getObject("body_id", UUID.class),
                rows.getString("session_reference"), instant(rows, "started_at"),
                nullableInstant(rows, "ended_at"), new ActorRef(rows.getString("chair")),
                GovernanceDeliberation.Status.valueOf(rows.getString("status")), rows.getInt("revision"));
    }

    private static GovernanceVote readVote(ResultSet rows) throws SQLException {
        return new GovernanceVote(rows.getObject("vote_id", UUID.class),
                rows.getObject("case_id", UUID.class), new ActorRef(rows.getString("voter")),
                GovernanceVote.Choice.valueOf(rows.getString("choice")), instant(rows, "cast_at"));
    }

    private static GovernanceDecision readDecision(ResultSet rows) throws SQLException {
        return new GovernanceDecision(rows.getObject("decision_id", UUID.class),
                rows.getObject("case_id", UUID.class), rows.getObject("framework_id", UUID.class),
                rows.getObject("mandate_id", UUID.class),
                GovernanceDecision.Nature.valueOf(rows.getString("nature")),
                DecisionEvaluation.Result.valueOf(rows.getString("result")),
                rows.getString("outcome_code"), rows.getString("rationale"),
                instant(rows, "decided_at"), rows.getInt("revision"),
                rows.getObject("supersedes_decision_id", UUID.class),
                rows.getString("supersession_reason"));
    }

    private static Instant instant(ResultSet rows, String column) throws SQLException {
        return rows.getTimestamp(column).toInstant();
    }

    private static Instant nullableInstant(ResultSet rows, String column) throws SQLException {
        Timestamp value = rows.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static void setInstant(PreparedStatement statement, int index, Instant value) throws SQLException {
        if (value == null) statement.setNull(index, java.sql.Types.TIMESTAMP_WITH_TIMEZONE);
        else statement.setTimestamp(index, Timestamp.from(value));
    }

    private <T> T inTransaction(String tenantId, SqlWork<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                try (PreparedStatement scope = connection.prepareStatement(
                        "SELECT set_config('app.tenant_id', ?, true)")) {
                    scope.setString(1, tenantId);
                    scope.execute();
                }
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (RuntimeException | SQLException | Error failure) {
                try { connection.rollback(); }
                catch (SQLException rollbackFailure) { failure.addSuppressed(rollbackFailure); }
                if (failure instanceof RuntimeException runtime) throw runtime;
                if (failure instanceof Error error) throw error;
                throw new GovernancePersistenceException("Governance transaction failed", failure);
            } finally {
                try { connection.setAutoCommit(previousAutoCommit); }
                catch (SQLException ignored) { }
            }
        } catch (SQLException failure) {
            throw new GovernancePersistenceException("Unable to acquire Governance database connection", failure);
        }
    }

    private static void requireTenant(String tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        if (tenantId.isBlank()) throw new IllegalArgumentException("tenantId must not be blank");
    }

    @FunctionalInterface
    private interface SqlWork<T> { T run(Connection connection) throws SQLException; }

    public static final class GovernancePersistenceException extends RuntimeException {
        public GovernancePersistenceException(String message, Throwable cause) { super(message, cause); }
    }

    public static final class ConcurrentGovernanceTransitionException extends RuntimeException {
        public ConcurrentGovernanceTransitionException(String message) { super(message); }
    }
}
