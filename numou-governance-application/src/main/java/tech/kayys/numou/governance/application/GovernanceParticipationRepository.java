package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.ActorRef;
import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.Recusal;
import tech.kayys.numou.governance.domain.SubjectRef;
import java.util.List;

/** Tenant-scoped read port for actor conflicts and case/subject-scoped recusals. */
public interface GovernanceParticipationRepository {
    List<ConflictOfInterest> findConflicts(String tenantId, ActorRef actor,
                                           String governanceCaseId, SubjectRef governedSubject);
    List<Recusal> findRecusals(String tenantId, ActorRef actor,
                               String governanceCaseId, SubjectRef governedSubject);
}
