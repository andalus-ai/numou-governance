# Numou Governance

Domain-neutral governance capability for organizations, ventures, partnerships and other governed subjects.

Governance owns governance frameworks, bodies, mandates, authority, deliberation, participation safeguards, decisions and resolutions. It does not own a workflow engine, identity registry, authorization engine, document store, generic audit platform, accounting ledger or payment executor.

## Modules
- `numou-governance-domain`: typed references, governance framework/body/mandate, effective-dated appointment/authority assignment, delegation-chain validation, conflict-of-interest and recusal models, governance cases and deliberation sessions, quorum/vote evaluation, immutable decisions and formal resolutions, versioned council/review profiles.
- `numou-governance-application`: trusted execution context, tenant-scoped authority/participation/case ports, actor- and case-bound decision evidence, and case lifecycle orchestration.
- `numou-governance-adapter`: JDBC persistence adapters and PostgreSQL migrations for immutable body-profile revisions, authority evaluation read models, tenant-scoped participation safeguards, and transactional governance case lifecycle persistence.

## Governance checks
1. **Security authorization** — whether the actor may access/invoke the operation (owned by Security).
2. **Business authority** — whether the actor has an effective mandate to make the decision (owned by Governance).
3. **Participation eligibility** — whether conflicts or recusals prohibit participation in the specific case (owned by Governance).

These checks are independent and must not be conflated.

See:
- [Council and Review Profiles](docs/architecture/COUNCIL-AND-REVIEW-PROFILES.md)
- [Governance Foundation](docs/architecture/GOVERNANCE-FOUNDATION.md)
- [Domain Ownership](docs/architecture/DOMAIN-OWNERSHIP-AND-BOUNDARIES.md)
- [Delegation, Conflict and Recusal](docs/architecture/DELEGATION-CONFLICT-AND-RECUSAL.md)
- [Roadmap](docs/architecture/ROADMAP.md)

## Decision semantics
- Opinions and recommendations are advisory; an approval or rejection is a governance outcome, not an execution command.
- A binding resolution is issued only from an approved `BINDING_RESOLUTION` decision.
- Ballot evaluation requires the caller to supply participants already cleared for participation. Conflict/recusal evaluation remains a separate required check.
- Corrections and successful appeals are represented by a new decision that references the superseded decision and a reason; existing decisions are not edited.
- Security authorization, workflow execution, evidence storage, audit delivery and business-operation execution remain external responsibilities.

## Persistence guarantees
- Profile revisions are append-only records; the current revision is held in a separate head table.
- Head advancement uses compare-and-set semantics. A stale or skipped revision fails instead of silently overwriting a newer profile.
- Tenant ID is part of every profile key and lookup predicate.
- Database constraints enforce revision uniqueness, supported profile/decision values and quorum invariants.
- Authority read models persist frameworks, mandates, appointments and authority assignments. Participation read models persist conflict declarations and recusals. Governance cases, deliberation sessions, ballots, decisions and resolutions are persisted in tenant-scoped tables. Case/session and case/decision transitions use transactional optimistic revision checks.

## Implementation status
M1–M4 establish the domain and application model, including authority/delegation/participation safeguards, case orchestration and council/review profiles. M5 begins production persistence with the profile revision adapter. Durable event delivery, declaration/recusal write history, REST/gRPC APIs and operational Security/Gamelan/Document integration remain future work.