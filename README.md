# Numou Governance

Domain-neutral governance capability for organizations, ventures, partnerships and other governed subjects.

The initial implementation establishes framework-neutral governance domain and application contracts. It does not provide a workflow engine, identity registry, authorization engine, document store, generic audit platform, accounting ledger or payment executor.

## Modules
- `numou-governance-domain`: typed references, governance framework/body/mandate, effective-dated appointment/authority assignment, delegation-chain validation, conflict-of-interest and recusal models, governance cases and deliberation sessions, quorum/vote evaluation, immutable decisions and formal resolutions, versioned council/review profiles.
- `numou-governance-application`: trusted execution context, tenant-scoped authority/participation/case ports, actor- and case-bound decision evidence, and case lifecycle orchestration.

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

## Implementation status
M1–M3 provide domain models and application orchestration contracts with automated tests. Case transitions and decision finalization are expressed as atomic repository-port operations; production adapters are not included. JDBC persistence, migrations, durable event delivery, APIs, production Security/Gamelan/Document integration and operational readiness remain future work.
