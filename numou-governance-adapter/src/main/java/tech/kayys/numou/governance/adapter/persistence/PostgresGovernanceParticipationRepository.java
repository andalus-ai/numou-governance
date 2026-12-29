package tech.kayys.numou.governance.adapter.persistence;

import tech.kayys.numou.governance.application.GovernanceParticipationRepository;
import tech.kayys.numou.governance.domain.ActorRef;
import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.Recusal;
import tech.kayys.numou.governance.domain.SubjectRef;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Tenant-scoped PostgreSQL read adapter for conflict declarations and recusals.
 *
 * <p>Queries return both globally-scoped records and records matching the
 * requested case/subject. Decision-type and effective-time semantics remain
 * in the domain evaluator, which receives the complete candidate set.</p>
 */
public final class PostgresGovernanceParticipationRepository
        implements GovernanceParticipationRepository {

    private static final String FIND_CONFLICTS = """
            SELECT conflict_id, actor, related_subject_type, related_subject_value,
                   decision_type, governance_case_id, status, valid_from, valid_until
              FROM governance.conflict_of_interest
             WHERE tenant_id = ? AND actor = ?
               AND (governance_case_id IS NULL OR governance_case_id = ?)
               AND (related_subject_type IS NULL
                    OR (related_subject_type = ? AND related_subject_value = ?))
             ORDER BY valid_from, conflict_id
            """;

    private static final String FIND_RECUSALS = """
            SELECT recusal_id, actor, governance_case_id, governed_subject_type,
                   governed_subject_value, decision_type, reason, valid_from,
                   valid_until, status
              FROM governance.recusal
             WHERE tenant_id = ? AND actor = ?
               AND (governance_case_id IS NULL OR governance_case_id = ?)
               AND (governed_subject_type IS NULL
                    OR (governed_subject_type = ? AND governed_subject_value = ?))
             ORDER BY valid_from, recusal_id
            """;

    private final DataSource dataSource;

    public PostgresGovernanceParticipationRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public List<ConflictOfInterest> findConflicts(String tenantId, ActorRef actor,
                                                   String governanceCaseId, SubjectRef governedSubject) {
        requireScope(tenantId, actor, governanceCaseId, governedSubject);
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_CONFLICTS)) {
            statement.setString(1, tenantId);
            statement.setString(2, actor.value());
            statement.setString(3, governanceCaseId);
            bindSubject(statement, 4, governedSubject);
            try (ResultSet rows = statement.executeQuery()) {
                List<ConflictOfInterest> conflicts = new ArrayList<>();
                while (rows.next()) conflicts.add(mapConflict(rows));
                return List.copyOf(conflicts);
            }
        } catch (SQLException failure) {
            throw persistenceFailure("conflicts", tenantId, actor, failure);
        }
    }

    @Override
    public List<Recusal> findRecusals(String tenantId, ActorRef actor,
                                      String governanceCaseId, SubjectRef governedSubject) {
        requireScope(tenantId, actor, governanceCaseId, governedSubject);
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_RECUSALS)) {
            statement.setString(1, tenantId);
            statement.setString(2, actor.value());
            statement.setString(3, governanceCaseId);
            bindSubject(statement, 4, governedSubject);
            try (ResultSet rows = statement.executeQuery()) {
                List<Recusal> recusals = new ArrayList<>();
                while (rows.next()) recusals.add(mapRecusal(rows));
                return List.copyOf(recusals);
            }
        } catch (SQLException failure) {
            throw persistenceFailure("recusals", tenantId, actor, failure);
        }
    }

    private static ConflictOfInterest mapConflict(ResultSet row) throws SQLException {
        return new ConflictOfInterest(
                row.getObject("conflict_id", UUID.class),
                new ActorRef(row.getString("actor")),
                subjectOrNull(row, "related_subject_type", "related_subject_value"),
                row.getString("decision_type"),
                row.getString("governance_case_id"),
                ConflictOfInterest.Status.valueOf(row.getString("status")),
                row.getTimestamp("valid_from").toInstant(),
                instantOrNull(row, "valid_until"));
    }

    private static Recusal mapRecusal(ResultSet row) throws SQLException {
        return new Recusal(
                row.getObject("recusal_id", UUID.class),
                new ActorRef(row.getString("actor")),
                row.getString("governance_case_id"),
                subjectOrNull(row, "governed_subject_type", "governed_subject_value"),
                row.getString("decision_type"),
                row.getString("reason"),
                row.getTimestamp("valid_from").toInstant(),
                instantOrNull(row, "valid_until"),
                Recusal.Status.valueOf(row.getString("status")));
    }

    private static SubjectRef subjectOrNull(ResultSet row, String typeColumn,
                                             String valueColumn) throws SQLException {
        String type = row.getString(typeColumn);
        String value = row.getString(valueColumn);
        return type == null ? null : new SubjectRef(type, value);
    }

    private static InstantValue unused() { return null; }

    private static java.time.Instant instantOrNull(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static void bindSubject(PreparedStatement statement, int start, SubjectRef subject)
            throws SQLException {
        if (subject == null) {
            statement.setNull(start, java.sql.Types.VARCHAR);
            statement.setNull(start + 1, java.sql.Types.VARCHAR);
        } else {
            statement.setString(start, subject.type());
            statement.setString(start + 1, subject.value());
        }
    }

    private static void requireScope(String tenantId, ActorRef actor,
                                     String governanceCaseId, SubjectRef governedSubject) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
        Objects.requireNonNull(actor, "actor");
        if (governanceCaseId == null || governanceCaseId.isBlank()) {
            throw new IllegalArgumentException("governanceCaseId must not be blank");
        }
        Objects.requireNonNull(governedSubject, "governedSubject");
    }

    private static IllegalStateException persistenceFailure(String operation, String tenantId,
                                                               ActorRef actor, SQLException failure) {
        return new IllegalStateException("Unable to load governance " + operation
                + " for actor " + actor.value() + " in tenant " + tenantId, failure);
    }

    private record InstantValue() {}
}
