package tech.kayys.numou.governance.application;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GovernanceTenantIdentityTest {

    @Test
    void keepsGovernanceKeyAndCanonicalPlatformIdAsDistinctIdentities() {
        UUID platformTenantId = UUID.randomUUID();
        GovernanceTenantIdentity identity =
                new GovernanceTenantIdentity("legacy/tenant:acme", platformTenantId);

        assertEquals("legacy/tenant:acme", identity.governanceTenantKey());
        assertEquals(platformTenantId, identity.platformTenantId());
    }

    @Test
    void rejectsBlankGovernanceTenantKey() {
        assertThrows(IllegalArgumentException.class,
                () -> new GovernanceTenantIdentity("  ", UUID.randomUUID()));
    }

    @Test
    void rejectsMissingCanonicalPlatformTenantId() {
        assertThrows(NullPointerException.class,
                () -> new GovernanceTenantIdentity("tenant-a", null));
    }

    @Test
    void resolverIsAnExplicitHostOwnedMapping() {
        UUID platformTenantId = UUID.randomUUID();
        GovernanceTenantIdentityResolver resolver = key ->
                new GovernanceTenantIdentity(key, platformTenantId);

        GovernanceTenantIdentity resolved = resolver.resolve("tenant-a");

        assertEquals("tenant-a", resolved.governanceTenantKey());
        assertEquals(platformTenantId, resolved.platformTenantId());
    }

    @Test
    void unknownTenantMustFailClosedAtHostResolver() {
        GovernanceTenantIdentityResolver resolver = key -> {
            throw new IllegalArgumentException("Unknown tenant");
        };

        assertThrows(IllegalArgumentException.class, () -> resolver.resolve("unknown"));
    }
}
