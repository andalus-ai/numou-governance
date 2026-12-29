# PostgreSQL Profile Persistence

## Scope

The first persistence adapter stores `GovernanceBodyProfile` revisions. It does not claim to persist the full Governance aggregate set. Frameworks, bodies, mandates, appointments, authority assignments, cases, sessions, ballots, decisions and resolutions remain application ports/domain models pending their own storage slices.

## Revision model

Two tables separate immutable profile content from the mutable current pointer:

- `governance.body_profile_revision` stores one row per tenant/profile revision. The row is never updated by the adapter.
- `governance.body_profile_head` stores the current revision for a tenant/body pair.

The database enforces unique `(tenant_id, body_id, revision)` and the head's foreign key ensures it points to a real revision. `appendRevision` inserts the revision and advances the head in one JDBC transaction. For revision 1 it creates the head; for later revisions it performs a compare-and-set update where the current revision must equal `newRevision - 1`. A stale, skipped or concurrent revision fails and rolls back the inserted revision.

This prevents a lost update without requiring the application service to read a revision and then perform an unsafe unconditional write.

## Tenant isolation

Every primary/unique key and every lookup predicate includes `tenant_id`. Tenant identifiers must be nonblank. This adapter does not accept a tenant from an HTTP payload; the composition/application boundary must pass the trusted tenant context into the repository port.

## Domain invariants

Database checks mirror the profile's supported kind, decision mode, decision nature and quorum constraints. The Java domain constructor remains the first validation boundary; database constraints protect persisted state from alternate writers and migration mistakes.

A Sharia Council is still represented as a profile kind. This schema does not add Sharia rules, methodology, evidence evaluation or rulings; those remain in `numou-sharia`.

## Transaction and event boundaries

The adapter's local transaction covers only profile revision insertion and head advancement. It does not pretend to coordinate writes to other aggregates or publish events. Transactional outbox integration will be added only after the shared Numou event/outbox contract and transaction ownership are confirmed. Gamelan remains the workflow execution owner.

## Verification

`PostgresGovernanceBodyProfileRepositoryIntegrationTest` runs the migration and repository against PostgreSQL through Testcontainers when Docker is available. It covers tenant-scoped reads, revision advancement, stale/skipped revision rejection and inactive current profiles.