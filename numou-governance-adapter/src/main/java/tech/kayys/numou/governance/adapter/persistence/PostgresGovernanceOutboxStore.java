package tech.kayys.numou.governance.adapter.persistence;

import tech.kayys.numou.governance.application.*;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** PostgreSQL SKIP LOCKED dispatcher store with tenant RLS and lease-token fencing. */
public final class PostgresGovernanceOutboxStore implements GovernanceOutboxStore {
    private final DataSource dataSource;

    public PostgresGovernanceOutboxStore(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public List<GovernanceOutboxLease> claimDue(String tenantId, Instant now, int limit,
                                                String owner, Duration leaseDuration) {
        requireTenant(tenantId);
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(leaseDuration, "leaseDuration");
        if (owner.isBlank() || owner.length() > 128) throw new IllegalArgumentException("invalid lease owner");
        if (limit < 1 || limit > 500 || leaseDuration.isZero() || leaseDuration.isNegative())
            throw new IllegalArgumentException("invalid claim bounds");
        Instant until = now.plus(leaseDuration);
        return transaction(tenantId, connection -> {
            List<GovernanceOutboxLease> claimed = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("""
                    WITH candidates AS (
                        SELECT tenant_id, event_id
                          FROM governance.governance_outbox
                         WHERE tenant_id = ?
                           AND next_attempt_at <= ?
                           AND (delivery_state = 'PENDING'
                                OR (delivery_state = 'IN_FLIGHT' AND lease_until <= ?))
                         ORDER BY next_attempt_at, occurred_at, event_id
                         FOR UPDATE SKIP LOCKED
                         LIMIT ?
                    )
                    UPDATE governance.governance_outbox o
                       SET delivery_state = 'IN_FLIGHT',
                           attempts = o.attempts + 1,
                           lease_owner = ?, lease_token = gen_random_uuid(), lease_until = ?
                      FROM candidates c
                     WHERE o.tenant_id = c.tenant_id AND o.event_id = c.event_id
                    RETURNING o.tenant_id, o.event_id, o.event_type, o.schema_version,
                              o.subject_type, o.subject_value, o.decision_type,
                              o.occurred_at, o.payload::text, o.attempts,
                              o.lease_owner, o.lease_token, o.lease_until
                    """)) {
                statement.setString(1, tenantId);
                statement.setTimestamp(2, Timestamp.from(now));
                statement.setTimestamp(3, Timestamp.from(now));
                statement.setInt(4, limit);
                statement.setString(5, owner);
                statement.setTimestamp(6, Timestamp.from(until));
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        GovernanceOutboxMessage message = new GovernanceOutboxMessage(
                                rows.getString("tenant_id"), rows.getObject("event_id", UUID.class),
                                rows.getString("event_type"), rows.getInt("schema_version"),
                                rows.getString("subject_type"), rows.getString("subject_value"),
                                rows.getString("decision_type"), rows.getTimestamp("occurred_at").toInstant(),
                                rows.getString("payload"), rows.getInt("attempts"));
                        claimed.add(new GovernanceOutboxLease(message, rows.getString("lease_owner"),
                                rows.getObject("lease_token", UUID.class),
                                rows.getTimestamp("lease_until").toInstant()));
                    }
                }
            }
            return List.copyOf(claimed);
        });
    }

    @Override
    public boolean markPublished(String tenantId, UUID eventId, UUID leaseToken, Instant publishedAt) {
        return updateLease(tenantId, eventId, leaseToken, """
                UPDATE governance.governance_outbox
                   SET delivery_state = 'PUBLISHED', published_at = ?,
                       lease_owner = NULL, lease_token = NULL, lease_until = NULL, last_error = NULL
                 WHERE tenant_id = ? AND event_id = ? AND delivery_state = 'IN_FLIGHT' AND lease_token = ?
                """, publishedAt, null, false);
    }

    @Override
    public boolean markFailed(String tenantId, UUID eventId, UUID leaseToken,
                              Instant retryAt, String error, boolean dead) {
        Objects.requireNonNull(retryAt, "retryAt");
        Objects.requireNonNull(error, "error");
        return updateLease(tenantId, eventId, leaseToken, """
                UPDATE governance.governance_outbox
                   SET delivery_state = ?, next_attempt_at = ?, last_error = ?,
                       lease_owner = NULL, lease_token = NULL, lease_until = NULL
                 WHERE tenant_id = ? AND event_id = ? AND delivery_state = 'IN_FLIGHT' AND lease_token = ?
                """, retryAt, error, dead);
    }

    private boolean updateLease(String tenantId, UUID eventId, UUID token, String sql,
                                Instant time, String error, boolean dead) {
        requireTenant(tenantId);
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(token, "leaseToken");
        return transaction(tenantId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                if (sql.contains("published_at")) {
                    statement.setTimestamp(1, Timestamp.from(time));
                    statement.setString(2, tenantId);
                    statement.setObject(3, eventId);
                    statement.setObject(4, token);
                } else {
                    statement.setString(1, dead ? "DEAD" : "PENDING");
                    statement.setTimestamp(2, Timestamp.from(time));
                    statement.setString(3, error);
                    statement.setString(4, tenantId);
                    statement.setObject(5, eventId);
                    statement.setObject(6, token);
                }
                return statement.executeUpdate() == 1;
            }
        });
    }

    private <T> T transaction(String tenantId, SqlWork<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            boolean autoCommit = connection.getAutoCommit();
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
                try { connection.rollback(); } catch (SQLException rollback) { failure.addSuppressed(rollback); }
                if (failure instanceof RuntimeException runtime) throw runtime;
                if (failure instanceof Error error) throw error;
                throw new PostgresGovernanceCaseRepository.GovernancePersistenceException(
                        "Governance outbox transaction failed", failure);
            } finally {
                try { connection.setAutoCommit(autoCommit); } catch (SQLException ignored) { }
            }
        } catch (SQLException failure) {
            throw new PostgresGovernanceCaseRepository.GovernancePersistenceException(
                    "Unable to acquire Governance outbox connection", failure);
        }
    }

    private static void requireTenant(String tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        if (tenantId.isBlank()) throw new IllegalArgumentException("tenantId must not be blank");
    }

    @FunctionalInterface private interface SqlWork<T> { T run(Connection connection) throws SQLException; }
}
