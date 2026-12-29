# Governance Roadmap

- [x] M0 — ownership and sibling-boundary audit at architecture level.
- [x] M1 foundation slice — Maven reactor, framework-neutral domain model, effective-dated authority evaluator, tenant-scoped application read port and trusted actor context.
- [x] M2 initial safeguards — bounded delegation-chain validation, conflict declarations, recusal records and tenant-scoped participation evaluation.
- [x] M3 domain slice — governance case/session lifecycle, quorum and ballot evaluation, immutable decision records, binding-resolution guard and supersession references for appeals/corrections.
- [x] M3 application slice — tenant-scoped case repository port, trusted actor checks, actor/case-bound authority and participation evidence, ballot recording, decision finalization and resolution issuance use cases. Persistence adapters remain future work.
- [x] M4 initial slice — versioned Council/review body profiles, advisory/voting/consensus mode invariants, tenant-scoped profile registration and mandate/profile compatibility checks. Sharia Council remains a profile variant; Sharia methodology stays in numou-sharia.
- [x] M5 first persistence slice — PostgreSQL profile revision schema and JDBC adapter with immutable revision rows, tenant-scoped keys, compare-and-set head advancement and Testcontainers integration coverage.
- [x] M5 authority read slice — PostgreSQL read adapter for frameworks, mandates, appointments and authority assignments, including tenant-scoped recursive delegation-chain loading. Write use cases and aggregate lifecycle persistence remain future work.
- [x] M5 participation read slice — PostgreSQL schema and tenant-scoped JDBC read adapter for conflict declarations and recusals, preserving global/case/subject scope, decision-type metadata, status and effective periods. Testcontainers coverage verifies tenant isolation and domain evaluator behavior.
- [x] M5 case lifecycle slice — tenant-scoped PostgreSQL persistence for governance cases, deliberation sessions, ballots, immutable decisions and formal resolutions. Case/session and case/decision transitions are transactional and compare-and-set guarded; ballots are unique per tenant/case/voter.
- [ ] M5 follow-up — write use cases and immutable declaration/status-transition history; transactional outbox based on confirmed shared Numou contracts; Security/Gamelan/Document integrations; APIs and operational readiness.

M1–M4 are domain/application contract slices, not production readiness. M5 now persists body profiles, authority read models, participation safeguards, and the governance case/decision lifecycle. Declaration/recusal write history, durable event delivery, service APIs and operational Security/Gamelan/Document integration remain future work. Delegation currently enforces framework/decision/outcome/time non-escalation; quantitative limits, mandate-specific delegation policies and durable delegation provenance remain future work.
