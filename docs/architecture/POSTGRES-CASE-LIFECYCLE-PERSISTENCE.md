# PostgreSQL Governance Case Lifecycle

## Scope

Migration `V4__governance_case_lifecycle.sql` persists the existing `GovernanceCaseRepository` contract:

- Governance cases and deliberation sessions
- Immutable ballots, unique per tenant, case and voter
- Immutable governance decisions and supersession references
- Formal resolutions linked to decisions

The adapter does not own case authorization, mandate evaluation, participation eligibility, quorum calculation, or resolution policy. Those remain in the application/domain layers.

## Atomic transitions

Beginning deliberation is one transaction: compare-and-set the case from OPEN at the expected revision to DELIBERATING at the next revision, then insert the initial session. If either step fails, the transaction rolls back.

Finalization is one transaction: compare-and-set the case from DELIBERATING at the expected revision to CLOSED at the next revision, close the one active deliberation session at the decision timestamp, then insert the immutable decision. A missing or invalid active session, or a failed decision insert, rolls back the complete transition.

Ballot insertion is conditional on the case still being in DELIBERATING and uses a database uniqueness constraint on tenant, case and voter. The ballot insert locks the case row while confirming its DELIBERATING state. Finalization takes the same row lock, so a concurrent ballot is serialized before closure or rejected after closure. Concurrent duplicate submissions cannot create multiple ballots for the same voter in a case.

## Tenant and integrity boundaries

Tenant ID participates in every primary key, foreign key and lookup predicate. Case numbers are unique per tenant and framework; session references and resolution numbers are unique per tenant. Foreign keys prevent cross-tenant references between cases, frameworks, mandates, sessions, decisions and resolutions.

A case may have multiple historical closed sessions but at most one open deliberation session. Decision and resolution records are append-only at the adapter boundary; corrections and appeals create new decision records that reference the superseded decision.

## Verification

Testcontainers integration tests apply migrations V1–V4 and verify case/session persistence, tenant isolation, optimistic concurrency rollback, ballot idempotency, atomic decision finalization and resolution persistence.
