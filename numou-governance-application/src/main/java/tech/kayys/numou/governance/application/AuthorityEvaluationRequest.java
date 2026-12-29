package tech.kayys.numou.governance.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Request data; actor and tenant are intentionally absent and come from trusted context. */
public record AuthorityEvaluationRequest(UUID frameworkId, UUID mandateId, UUID appointmentId,
                                          String decisionType, String requestedOutcome, Instant effectiveAt) {
    public AuthorityEvaluationRequest {
        Objects.requireNonNull(frameworkId, "frameworkId");
        Objects.requireNonNull(mandateId, "mandateId");
        Objects.requireNonNull(appointmentId, "appointmentId");
        Objects.requireNonNull(decisionType, "decisionType");
        Objects.requireNonNull(requestedOutcome, "requestedOutcome");
        Objects.requireNonNull(effectiveAt, "effectiveAt");
        if (decisionType.isBlank() || requestedOutcome.isBlank())
            throw new IllegalArgumentException("decisionType and requestedOutcome must not be blank");
    }
}
