package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.Mandate;
import java.util.Optional;
import java.util.UUID;

public interface GovernanceMandateRepository {
    Optional<Mandate> findMandate(String tenantId, UUID mandateId);
}