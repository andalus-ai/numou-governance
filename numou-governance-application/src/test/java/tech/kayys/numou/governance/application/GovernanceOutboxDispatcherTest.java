package tech.kayys.numou.governance.application;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GovernanceOutboxDispatcherTest {
    private static final Instant NOW = Instant.parse("2026-12-30T03:00:00Z");

    @Test
    void publishesThenAcknowledgesUsingLeaseToken() {
        FakeStore store = new FakeStore(List.of(lease(1)));
        List<UUID> published = new ArrayList<>();
        GovernanceOutboxDispatcher dispatcher = new GovernanceOutboxDispatcher(
                store, message -> published.add(message.eventId()), 5);

        var result = dispatcher.dispatch("tenant-a", NOW, 10, "worker-a", Duration.ofSeconds(30));

        assertEquals(1, result.claimed());
        assertEquals(1, result.published());
        assertEquals(0, result.retried());
        assertEquals(List.of(store.lease.message().eventId()), published);
        assertEquals(store.lease.token(), store.acknowledgedToken);
    }

    @Test
    void failedPublishSchedulesRetryWithBackoff() {
        FakeStore store = new FakeStore(List.of(lease(2)));
        GovernanceOutboxDispatcher dispatcher = new GovernanceOutboxDispatcher(
                store, message -> { throw new IllegalStateException("broker unavailable"); }, 5);

        var result = dispatcher.dispatch("tenant-a", NOW, 10, "worker-a", Duration.ofSeconds(30));

        assertEquals(1, result.retried());
        assertEquals(0, result.dead());
        assertEquals(NOW.plusSeconds(2), store.retryAt);
        assertTrue(store.lastError.contains("broker unavailable"));
    }

    @Test
    void exhaustedAttemptsMoveEventToDeadLetterState() {
        FakeStore store = new FakeStore(List.of(lease(5)));
        GovernanceOutboxDispatcher dispatcher = new GovernanceOutboxDispatcher(
                store, message -> { throw new IllegalStateException("permanent failure"); }, 5);

        var result = dispatcher.dispatch("tenant-a", NOW, 10, "worker-a", Duration.ofSeconds(30));

        assertEquals(1, result.dead());
        assertTrue(store.dead);
    }

    @Test
    void staleLeaseCannotBeAcknowledged() {
        FakeStore store = new FakeStore(List.of(lease(1)));
        store.acceptLease = false;
        GovernanceOutboxDispatcher dispatcher = new GovernanceOutboxDispatcher(
                store, message -> {}, 5);

        var result = dispatcher.dispatch("tenant-a", NOW, 10, "worker-a", Duration.ofSeconds(30));

        assertEquals(1, result.fenced());
        assertEquals(0, result.published());
    }

    private static GovernanceOutboxLease lease(int attempts) {
        var message = new GovernanceOutboxMessage("tenant-a", UUID.randomUUID(),
                "GovernanceDecisionRecorded", 1, "SYIRKAH_CALCULATION",
                "calc-1", "SYIRKAH_CALCULATION_APPROVAL", NOW,
                "{\"eventId\":\"event\"}", attempts);
        return new GovernanceOutboxLease(message, "worker-a", UUID.randomUUID(), NOW.plusSeconds(30));
    }

    private static final class FakeStore implements GovernanceOutboxStore {
        private final List<GovernanceOutboxLease> leases;
        private GovernanceOutboxLease lease;
        private UUID acknowledgedToken;
        private Instant retryAt;
        private String lastError;
        private boolean dead;
        private boolean acceptLease = true;

        private FakeStore(List<GovernanceOutboxLease> leases) {
            this.leases = leases;
        }

        @Override public List<GovernanceOutboxLease> claimDue(String tenantId, Instant now, int limit,
                                                               String owner, Duration leaseDuration) {
            lease = leases.get(0);
            return leases;
        }
        @Override public boolean markPublished(String tenantId, UUID eventId, UUID token, Instant at) {
            acknowledgedToken = token;
            return acceptLease;
        }
        @Override public boolean markFailed(String tenantId, UUID eventId, UUID token,
                                            Instant retryAt, String error, boolean dead) {
            this.retryAt = retryAt;
            this.lastError = error;
            this.dead = dead;
            return acceptLease;
        }
    }
}
