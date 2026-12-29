package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.GovernanceBody;
import java.util.Optional;
import java.util.UUID;

public interface GovernanceBodyRepository {
    Optional<GovernanceBody> findBody(String tenantId, UUID bodyId);
}