# Governance Decision Outbox and Subject References

## Purpose

Governance decisions can authorize a downstream bounded context to proceed, but Governance must not call that context synchronously as part of decision finalization. It records an immutable decision and publishes a durable integration event through its transactional outbox.

## Event contract

`GovernanceDecisionRecorded` contains:
- stable event ID derived from the immutable decision ID;
- tenant ID from trusted `GovernanceExecutionContext`;
- typed `SubjectRef` identifying the governed subject without copying its master data;
- the governed case decision type, allowing consumers to validate the exact decision workflow;
- immutable `GovernanceDecision`;
- trusted actor reference, decision time and correlation ID.

Consumers must route by the exact subject type and resolve subject-owned details from the owning bounded context. They must not infer identity from case number, title, rationale or outcome text.

The legacy `finalizeDecision` overload publishes a `GOVERNANCE_CASE` subject reference. Integrations governing an external aggregate must use the overload that supplies an explicit typed subject reference.

## Atomicity contract

`GovernanceCaseRepository.finalizeCase` now accepts the event alongside the closed case and decision. Its implementation is required to atomically:
1. compare-and-set the case revision;
2. persist the closed case;
3. persist the immutable decision;
4. append the event to the governance outbox.

The event must not be sent to a broker before commit or inserted in a second transaction. Delivery is at-least-once; consumers must deduplicate by event ID. `PostgresGovernanceCaseRepository` implements this contract by updating the case, inserting the immutable decision and inserting the JSONB outbox envelope on one JDBC connection and transaction. PostgreSQL row-level security is enabled for the case, deliberation, vote, decision, resolution and outbox tables. Delivery is intentionally a separate worker concern.

## Persistence implementation\n\nMigration `V4__governance_cases_decisions_outbox.sql` adds tenant-scoped tables and constraints for the case lifecycle, deliberations, unique participant ballots, immutable decision lineage, formal resolutions and outbox delivery state. The repository uses transaction-local tenant context, explicit tenant predicates, optimistic case revisions and row locking to serialize ballot insertion against case finalization.\n\n## Syirkah calculation approval mapping

A Syirkah integration uses `SubjectRef("SYIRKAH_CALCULATION", calculationId)`. Governance remains domain-neutral and does not receive or store the calculation hash, agreement terms, currency or Sharia policy data.

The Syirkah consumer resolves the calculation ID against the authoritative Syirkah calculation snapshot, verifies the snapshot is still the intended immutable subject, then creates its local approval-evidence projection:
- `approvalId`: governance decision ID;
- `approvedBy`: governance actor reference;
- `approvedAt`: decision timestamp;
- calculation hash, agreement ID/revision and Sharia policy ID/version: read from the Syirkah snapshot.

Only an approved decision with the expected subject type and decision type may authorize materialization. Rejection, supersession or revocation handling must be explicit; a generic decision event is not itself a Syirkah ledger append.

## Boundaries

- Governance owns authority evaluation, deliberation, decisions and the outbox record.
- Syirkah owns calculation snapshots, calculation-to-partner-ledger materialization and its local approval-evidence projection.
- Security still authorizes access independently from Governance authority.
- Outbox delivery does not imply successful Syirkah materialization, Finance posting or cash settlement.

## Outbox delivery worker

`GovernanceOutboxDispatcher` runs as an independently scheduled worker for one tenant at a time. It claims due events through `PostgresGovernanceOutboxStore` using PostgreSQL `FOR UPDATE SKIP LOCKED`, increments the attempt count, and assigns a bounded lease with a fresh fencing token. Expired in-flight leases can be reclaimed by another worker.

The dispatcher passes the stored JSON envelope unchanged to the `GovernanceDecisionEventPublisher` port. A successful publish is acknowledged only when the current lease token still matches. A failed publish clears the lease and schedules exponential retry (capped at 15 minutes); events reaching the configured attempt ceiling move to `DEAD`. A stale worker cannot acknowledge or overwrite a newer lease.

Delivery is at-least-once, not exactly-once: a process can publish successfully and crash before acknowledgement. Every consumer must persist its event-ID deduplication result atomically with its own projection. The worker is deliberately transport- and scheduler-neutral; deployment wiring supplies a broker publisher, tenant scheduler, worker identity, batch size, lease duration and maximum attempts. The database role used by the worker must have tenant-scoped access to the outbox tables and must set `app.tenant_id` for each claim/ack transaction.

The worker does not synchronously call Syirkah from Governance finalization and does not claim that downstream processing has completed.
