# Governance Decision Outbox and Subject References

## Purpose

Governance decisions can authorize a downstream bounded context to proceed, but Governance must not call that context synchronously as part of decision finalization. It records an immutable decision and publishes a durable integration event through its transactional outbox.

## Event contract

`GovernanceDecisionRecorded` contains:
- stable event ID derived from the immutable decision ID;
- tenant ID from trusted `GovernanceExecutionContext`;
- typed `SubjectRef` identifying the governed subject without copying its master data;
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

The event must not be sent to a broker before commit or inserted in a second transaction. Delivery is at-least-once; consumers must deduplicate by event ID. A future persistence adapter must implement this contract in its database transaction.

## Syirkah calculation approval mapping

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