package tech.kayys.numou.governance.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Tenant-scoped lease and acknowledgement port for at-least-once outbox delivery. */
public interface GovernanceOutboxStore {
    List<GovernanceOutboxLease> claimDue(String tenantId, Instant now, int limit,
                                         String owner, Duration leaseDuration);
    boolean markPublished(String tenantId, UUID eventId, UUID leaseToken, Instant publishedAt);
    boolean markFailed(String tenantId, UUID eventId, UUID leaseToken, Instant retryAt,
                       String error, boolean dead);
}
