package tech.kayys.numou.governance.application;

import java.util.Objects;
import java.util.UUID;

/**
 * Explicit association between Governance's persisted tenant key and Numou's
 * canonical platform tenant identity.
 *
 * <p>The two identifiers have different compatibility contracts: the
 * Governance key preserves this module's existing tenant-scoped storage,
 * while the UUID is the canonical identity used by shared platform services
 * such as the event envelope and reliability outbox. Neither value is
 * derived from the other.
 */
public record GovernanceTenantIdentity(String governanceTenantKey, UUID platformTenantId) {
    public GovernanceTenantIdentity {
        Objects.requireNonNull(governanceTenantKey, "governanceTenantKey");
        Objects.requireNonNull(platformTenantId, "platformTenantId");
        if (governanceTenantKey.isBlank()) {
            throw new IllegalArgumentException("governanceTenantKey must not be blank");
        }
    }
}
