package tech.kayys.numou.governance.domain;

import java.util.Objects;
import java.util.UUID;

/** Eligibility to participate, separate from business authority and Security access. */
public record ParticipationDecision(boolean eligible, Reason reason, UUID conflictId, UUID recusalId) {
    public ParticipationDecision { Objects.requireNonNull(reason, "reason"); }
    public enum Reason { ELIGIBLE, ACTIVE_CONFLICT, ACTIVE_RECUSAL }
}
