# Governance Roadmap

- [x] M0 — ownership and sibling-boundary audit at architecture level.
- [x] M1 foundation slice — Maven reactor, framework-neutral domain model, effective-dated authority evaluator, tenant-scoped application read port and trusted actor context.
- [x] M2 initial safeguards — bounded delegation-chain validation, conflict declarations, recusal records and tenant-scoped participation evaluation.
- [x] M3 domain slice — governance case/session lifecycle, quorum and ballot evaluation, immutable decision records, binding-resolution guard and supersession references for appeals/corrections.
- [x] M3 application slice — tenant-scoped case repository port, trusted actor checks, actor/case-bound authority and participation evidence, ballot recording, decision finalization and resolution issuance use cases. Persistence adapters remain future work.
- [x] M4 initial slice — versioned Council/review body profiles, advisory/voting/consensus mode invariants, tenant-scoped profile registration and mandate/profile compatibility checks. Sharia Council remains a profile variant; Sharia methodology stays in numou-sharia.
- [ ] M5 — JDBC persistence, migrations, outbox, Security/Gamelan/Document adapters, APIs and integration verification.

M1–M3 are domain/application contract slices, not production readiness. No JDBC persistence, event delivery, runtime Security adapter or API is included. Delegation currently enforces framework/decision/outcome/time non-escalation; quantitative limits, mandate-specific delegation policies and durable delegation provenance remain future work.
