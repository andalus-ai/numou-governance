package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.Recusal;
import java.util.UUID;

/** Host integration point for mandate/security checks on administrative status changes. */
public interface GovernanceParticipationCommandAuthorizer {
    void authorizeConflictAssessment(GovernanceExecutionContext context, UUID conflictId,
                                     ConflictOfInterest.Status nextStatus);
    void authorizeRecusalAdministration(GovernanceExecutionContext context, UUID recusalId,
                                        Recusal.Status nextStatus);
}
