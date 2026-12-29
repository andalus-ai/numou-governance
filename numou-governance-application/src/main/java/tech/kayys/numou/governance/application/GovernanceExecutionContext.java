package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ActorRef;
import java.util.Objects;

/** Trusted host-supplied execution context; never construct from untrusted request fields. */
public record GovernanceExecutionContext(String tenantId, ActorRef actor, String correlationId) {
    public GovernanceExecutionContext {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(correlationId, "correlationId");
        if (tenantId.isBlank() || correlationId.isBlank())
            throw new IllegalArgumentException("tenantId and correlationId must not be blank");
    }
}
