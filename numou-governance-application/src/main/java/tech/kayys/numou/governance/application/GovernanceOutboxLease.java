package tech.kayys.numou.governance.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Fenced lease: only the current token may acknowledge or release this event. */
public record GovernanceOutboxLease(
        GovernanceOutboxMessage message, String owner, UUID token, Instant until) {
    public GovernanceOutboxLease {
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(token, "token");
        Objects.requireNonNull(until, "until");
        if (owner.isBlank()) throw new IllegalArgumentException("owner must not be blank");
    }
}
