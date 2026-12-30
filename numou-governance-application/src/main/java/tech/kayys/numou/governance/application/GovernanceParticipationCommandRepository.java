package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.Recusal;
import java.util.UUID;

/** Tenant-scoped commands for immutable participation declarations and status revisions. */
public interface GovernanceParticipationCommandRepository {
    int declareConflict(String tenantId, ConflictOfInterest declaration);
    int transitionConflict(String tenantId, UUID conflictId, int expectedRevision,
                           ConflictOfInterest.Status nextStatus);
    int declareRecusal(String tenantId, Recusal declaration);
    int transitionRecusal(String tenantId, UUID recusalId, int expectedRevision,
                          Recusal.Status nextStatus);
}
