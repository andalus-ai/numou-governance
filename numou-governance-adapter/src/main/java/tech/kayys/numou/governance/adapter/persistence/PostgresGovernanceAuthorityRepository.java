package tech.kayys.numou.governance.adapter.persistence;

import tech.kayys.numou.governance.application.GovernanceAuthorityRepository;
import tech.kayys.numou.governance.domain.ActorRef;
import tech.kayys.numou.governance.domain.Appointment;
import tech.kayys.numou.governance.domain.AuthorityAssignment;
import tech.kayys.numou.governance.domain.GovernanceFramework;
import tech.kayys.numou.governance.domain.Mandate;
import tech.kayys.numou.governance.domain.SubjectRef;

import javax.sql.DataSource;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** PostgreSQL read adapter for governance framework and authority records. */
public final class PostgresGovernanceAuthorityRepository implements GovernanceAuthorityRepository {

    private static final String FIND_FRAMEWORK = """
            SELECT framework_id, subject_type, subject_value, name, revision, active
              FROM governance.framework
             WHERE tenant_id = ? AND framework_id = ?
            """;
    private static final String FIND_MANDATE = """
            SELECT mandate_id, framework_id, body_id, decision_type, allowed_outcomes,
                   valid_from, valid_until, revision, active
              FROM governance.mandate
             WHERE tenant_id = ? AND mandate_id = ?
            """;
    private static final String FIND_APPOINTMENT = """
            SELECT appointment_id, body_id, appointee, role, valid_from, valid_until, active
              FROM governance.appointment
             WHERE tenant_id = ? AND appointment_id = ?
            """;
    private static final String FIND_ASSIGNMENTS = """
            WITH RECURSIVE authority_chain AS (
                SELECT a.assignment_id, a.framework_id, a.holder, a.decision_type,
                       a.allowed_outcomes, a.valid_from, a.valid_until,
                       a.delegated_from_assignment_id, a.active, 0 AS depth
                  FROM governance.authority_assignment a
                 WHERE a.tenant_id = ? AND a.framework_id = ? AND a.holder = ?
                UNION
                SELECT parent.assignment_id, parent.framework_id, parent.holder,
                       parent.decision_type, parent.allowed_outcomes, parent.valid_from,
                       parent.valid_until, parent.delegated_from_assignment_id,
                       parent.active, child.depth + 1
                  FROM governance.authority_assignment parent
                  JOIN authority_chain child
                    ON child.delegated_from_assignment_id = parent.assignment_id
                 WHERE parent.tenant_id = ? AND parent.framework_id = ?
                   AND child.depth < 32
            )
            SELECT DISTINCT assignment_id, framework_id, holder, decision_type,
                   allowed_outcomes, valid_from, valid_until,
                   delegated_from_assignment_id, active
              FROM authority_chain
             ORDER BY assignment_id
            """;

    private final DataSource dataSource;

    public PostgresGovernanceAuthorityRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public Optional<GovernanceFramework> findFramework(String tenantId, UUID frameworkId) {
        requireTenant(tenantId);
        Objects.requireNonNull(frameworkId, "frameworkId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_FRAMEWORK)) {
            s.setString(1, tenantId);
            s.setObject(2, frameworkId);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) return Optional.empty();
                return Optional.of(new GovernanceFramework(
                        r.getObject("framework_id", UUID.class),
                        new SubjectRef(r.getString("subject_type"), r.getString("subject_value")),
                        r.getString("name"), r.getInt("revision"), r.getBoolean("active")));
            }
        } catch (SQLException e) {
            throw persistenceFailure("framework", frameworkId, e);
        }
    }

    @Override
    public Optional<Mandate> findMandate(String tenantId, UUID mandateId) {
        requireTenant(tenantId);
        Objects.requireNonNull(mandateId, "mandateId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_MANDATE)) {
            s.setString(1, tenantId);
            s.setObject(2, mandateId);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) return Optional.empty();
                return Optional.of(new Mandate(
                        r.getObject("mandate_id", UUID.class),
                        r.getObject("framework_id", UUID.class),
                        r.getObject("body_id", UUID.class),
                        r.getString("decision_type"), readStrings(r, "allowed_outcomes"),
                        r.getTimestamp("valid_from").toInstant(),
                        instantOrNull(r, "valid_until"), r.getInt("revision"),
                        r.getBoolean("active")));
            }
        } catch (SQLException e) {
            throw persistenceFailure("mandate", mandateId, e);
        }
    }

    @Override
    public Optional<Appointment> findAppointment(String tenantId, UUID appointmentId) {
        requireTenant(tenantId);
        Objects.requireNonNull(appointmentId, "appointmentId");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_APPOINTMENT)) {
            s.setString(1, tenantId);
            s.setObject(2, appointmentId);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) return Optional.empty();
                return Optional.of(new Appointment(
                        r.getObject("appointment_id", UUID.class),
                        r.getObject("body_id", UUID.class),
                        new ActorRef(r.getString("appointee")), r.getString("role"),
                        r.getTimestamp("valid_from").toInstant(),
                        instantOrNull(r, "valid_until"), r.getBoolean("active")));
            }
        } catch (SQLException e) {
            throw persistenceFailure("appointment", appointmentId, e);
        }
    }

    @Override
    public List<AuthorityAssignment> findAssignmentsForEvaluation(
            String tenantId, UUID frameworkId, ActorRef holder) {
        requireTenant(tenantId);
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(holder, "holder");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement(FIND_ASSIGNMENTS)) {
            s.setString(1, tenantId);
            s.setObject(2, frameworkId);
            s.setString(3, holder.value());
            s.setString(4, tenantId);
            s.setObject(5, frameworkId);
            try (ResultSet r = s.executeQuery()) {
                java.util.ArrayList<AuthorityAssignment> result = new java.util.ArrayList<>();
                while (r.next()) {
                    result.add(new AuthorityAssignment(
                            r.getObject("assignment_id", UUID.class),
                            r.getObject("framework_id", UUID.class),
                            new ActorRef(r.getString("holder")),
                            r.getString("decision_type"), readStrings(r, "allowed_outcomes"),
                            r.getTimestamp("valid_from").toInstant(),
                            instantOrNull(r, "valid_until"),
                            r.getObject("delegated_from_assignment_id", UUID.class),
                            r.getBoolean("active")));
                }
                return List.copyOf(result);
            }
        } catch (SQLException e) {
            throw persistenceFailure("authority assignments for " + holder.value(), frameworkId, e);
        }
    }

    private static Set<String> readStrings(ResultSet row, String column) throws SQLException {
        Array value = row.getArray(column);
        try {
            return Arrays.stream((String[]) value.getArray())
                    .collect(Collectors.toCollection(HashSet::new));
        } finally {
            value.free();
        }
    }

    private static java.time.Instant instantOrNull(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
    }

    private static IllegalStateException persistenceFailure(String kind, UUID id, SQLException cause) {
        return new IllegalStateException("Unable to load governance " + kind + " " + id, cause);
    }
}