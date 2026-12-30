package tech.kayys.numou.governance.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Delivers committed events at least once. A successful publish followed by a lost
 * acknowledgement may be redelivered; consumers must deduplicate by eventId.
 */
public final class GovernanceOutboxDispatcher {
    private static final Duration MAX_BACKOFF = Duration.ofMinutes(15);
    private final GovernanceOutboxStore store;
    private final GovernanceDecisionEventPublisher publisher;
    private final int maxAttempts;

    public GovernanceOutboxDispatcher(GovernanceOutboxStore store,
                                      GovernanceDecisionEventPublisher publisher,
                                      int maxAttempts) {
        this.store = Objects.requireNonNull(store, "store");
        this.publisher = Objects.requireNonNull(publisher, "publisher");
        if (maxAttempts < 1) throw new IllegalArgumentException("maxAttempts must be positive");
        this.maxAttempts = maxAttempts;
    }

    public DispatchResult dispatch(String tenantId, Instant now, int limit,
                                   String workerId, Duration leaseDuration) {
        Objects.requireNonNull(now, "now");
        if (limit < 1 || limit > 500) throw new IllegalArgumentException("limit must be between 1 and 500");
        if (leaseDuration == null || leaseDuration.isZero() || leaseDuration.isNegative())
            throw new IllegalArgumentException("leaseDuration must be positive");
        List<GovernanceOutboxLease> leases =
                store.claimDue(tenantId, now, limit, workerId, leaseDuration);
        int published = 0, retried = 0, dead = 0, fenced = 0;
        for (GovernanceOutboxLease lease : leases) {
            try {
                publisher.publish(lease.message());
                if (store.markPublished(tenantId, lease.message().eventId(),
                        lease.token(), Instant.now())) published++;
                else fenced++;
            } catch (Exception failure) {
                boolean terminal = lease.message().attempts() >= maxAttempts;
                Instant retryAt = now.plus(backoff(lease.message().attempts()));
                String reason = failure.getClass().getSimpleName() + ": " + String.valueOf(failure.getMessage());
                if (reason.length() > 2000) reason = reason.substring(0, 2000);
                if (store.markFailed(tenantId, lease.message().eventId(), lease.token(),
                        retryAt, reason, terminal)) {
                    if (terminal) dead++; else retried++;
                } else fenced++;
            }
        }
        return new DispatchResult(leases.size(), published, retried, dead, fenced);
    }

    private static Duration backoff(int attempt) {
        int exponent = Math.min(20, Math.max(0, attempt - 1));
        long seconds = Math.min(MAX_BACKOFF.toSeconds(), 1L << exponent);
        return Duration.ofSeconds(seconds);
    }

    public record DispatchResult(int claimed, int published, int retried, int dead, int fenced) {}
}
