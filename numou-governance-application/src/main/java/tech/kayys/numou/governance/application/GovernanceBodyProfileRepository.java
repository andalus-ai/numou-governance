package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.GovernanceBodyProfile;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped profile persistence port. Implementations enforce unique body/revision and immutable revisions. */
public interface GovernanceBodyProfileRepository {
    void appendRevision(String tenantId, GovernanceBodyProfile profile);
    Optional<GovernanceBodyProfile> findActiveForBody(String tenantId, UUID bodyId);
}