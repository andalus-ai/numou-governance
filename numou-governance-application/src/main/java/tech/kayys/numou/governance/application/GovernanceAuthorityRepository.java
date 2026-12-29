package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped read port; returned delegation grants must include all ancestor assignments. */
public interface GovernanceAuthorityRepository {
    Optional<GovernanceFramework> findFramework(String tenantId, UUID frameworkId);
    Optional<Mandate> findMandate(String tenantId, UUID mandateId);
    Optional<Appointment> findAppointment(String tenantId, UUID appointmentId);

    /**
     * Returns grants held by {@code holder} plus the complete ancestor chain for each grant.
     * Implementations must enforce tenant scope in both queries and database constraints.
     */
    List<AuthorityAssignment> findAssignmentsForEvaluation(String tenantId, UUID frameworkId, ActorRef holder);
}
