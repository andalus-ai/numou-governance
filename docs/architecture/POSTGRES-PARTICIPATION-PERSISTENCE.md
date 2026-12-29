# PostgreSQL Participation Safeguards

## Scope

Migration `V3__governance_participation_safeguards.sql` creates tenant-scoped records for conflict-of-interest declarations and recusals. `PostgresGovernanceParticipationRepository` implements the existing application read port.

The adapter returns globally scoped records and records scoped to the requested governance case and governed subject. It deliberately retains decision-type, status and effective-period fields for the domain `ParticipationEvaluator`; it does not duplicate those policy rules in SQL.

## Isolation and integrity

- Tenant ID participates in each primary key and every read predicate.
- Actor is always constrained by the authenticated actor supplied by the trusted application context.
- Subject type/value are either both present or both absent.
- Optional case and subject scopes are matched as global-or-exact; unrelated scoped records are not returned.
- Database checks constrain supported lifecycle statuses and valid time intervals.
- Conflict evidence files remain owned by Document. This schema stores declaration metadata, not evidence content.

## Lifecycle boundary

This increment is a read adapter plus schema. It does not yet expose declaration/assessment/recusal write use cases or status-transition history. Those require explicit application commands and append-only transition semantics rather than unrestricted row updates. The existing domain evaluator remains the sole authority for whether DECLARED/CONFIRMED conflicts or ACTIVE recusals block participation at a given instant.

Security authorization and business authority remain independent checks. No generic audit service, workflow engine, identity registry or document store is introduced.

## Verification

The Testcontainers integration test applies migrations V1–V3 and verifies tenant isolation, global/case/subject scope, status and validity preservation, and the interaction with the domain participation evaluator.
