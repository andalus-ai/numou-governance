package tech.kayys.numou.governance.application;

/**
 * Resolves a trusted Governance tenant key to the canonical Numou tenant ID.
 *
 * <p>The host implements this port using its authoritative tenant/identity
 * registry. Implementations must fail closed when the key is unknown,
 * disabled, ambiguous or not associated with a platform tenant.
 *
 * <p>Implementations must not derive the UUID by parsing, hashing, truncating
 * or otherwise transforming the Governance tenant key. The mapping is an
 * explicit identity relationship owned by the host tenancy boundary.
 */
@FunctionalInterface
public interface GovernanceTenantIdentityResolver {
    GovernanceTenantIdentity resolve(String trustedGovernanceTenantKey);
}
