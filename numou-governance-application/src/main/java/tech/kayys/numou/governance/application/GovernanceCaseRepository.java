package tech.kayys.numou.governance.application;

import tech.kayys.numou.governance.domain.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tenant-scoped persistence port for governance case aggregates.
 *
 * Implementations must enforce tenant predicates and unique constraints in storage.
 * The compound transition methods are atomic and use optimistic revision checks.
 */
public interface GovernanceCaseRepository {
    void createCase(String tenantId, GovernanceCase governanceCase);
    Optional<GovernanceCase> findCase(String tenantId, UUID caseId);
    Optional<GovernanceDeliberation> findDeliberation(String tenantId, UUID deliberationId);
    List<GovernanceVote> findVotes(String tenantId, UUID caseId);
    Optional<GovernanceDecision> findDecision(String tenantId, UUID decisionId);
    Optional<GovernanceResolution> findResolution(String tenantId, UUID resolutionId);

    /** Atomically advances an OPEN case and creates its first deliberation session. */
    void beginDeliberation(String tenantId, int expectedCaseRevision,
                           GovernanceCase deliberatingCase, GovernanceDeliberation session);

    /**
     * Inserts a ballot once per (tenant, case, voter). Returns false when that voter
     * already has a ballot; implementations must enforce this under concurrency.
     */
    boolean recordVoteIfAbsent(String tenantId, GovernanceVote vote);

    /**
     * Atomically closes the case, persists its immutable decision and appends
     * the integration event to the transactional outbox. Implementations must
     * not publish the event before commit or persist it in a second transaction.
     */
    void finalizeCase(String tenantId, int expectedCaseRevision,
                      GovernanceCase closedCase, GovernanceDecision decision,
                      GovernanceDecisionRecorded event);

    /** Persists a resolution once; duplicate resolution identifiers must fail safely. */
    void issueResolution(String tenantId, GovernanceResolution resolution);
}
