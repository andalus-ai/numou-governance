# Governance Roadmap

- [x] M0 — ownership and sibling-boundary audit at architecture level.
- [x] M1 foundation slice — Maven reactor, framework-neutral domain model, effective-dated authority evaluator, tenant-scoped application read port and trusted actor context.
- [x] M2 initial safeguards — bounded delegation-chain validation, conflict declarations, recusal records and tenant-scoped participation evaluation.
- [x] M3 domain slice — governance case/session lifecycle, quorum and ballot evaluation, immutable decision records, binding-resolution guard and supersession references for appeals/corrections. Application persistence/orchestration remains future work.
- [ ] M4 — Council/review profiles and optional Sharia Council integration.
- [ ] M5 — JDBC persistence, migrations, outbox, Security/Gamelan/Document adapters, APIs and integration verification.

M1 and M2 are domain/application contract slices, not production readiness. No JDBC persistence, event delivery, runtime Security adapter or API is included. Delegation currently enforces framework/decision/outcome/time non-escalation; quantitative limits, mandate-specific delegation policies and durable delegation provenance remain future work.
