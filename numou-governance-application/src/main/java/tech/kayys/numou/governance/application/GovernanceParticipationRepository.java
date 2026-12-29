package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.Recusal;
import java.util.List;

/** Tenant-scoped participation-control read port. */
public interface GovernanceParticipationRepository {
    List<ConflictOfInterest> findConflicts(String tenantId, String governanceCaseId);
    List<Recusal> findRecusals(String tenantId, String governanceCaseId);
}
