package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped read port. Implementations must enforce tenant scope in queries and constraints. */
public interface GovernanceAuthorityRepository {
    Optional<GovernanceFramework> findFramework(String tenantId, UUID frameworkId);
    Optional<Mandate> findMandate(String tenantId, UUID mandateId);
    Optional<Appointment> findAppointment(String tenantId, UUID appointmentId);
    List<AuthorityAssignment> findAssignments(String tenantId, UUID frameworkId, ActorRef holder);
}
