# Numou Governance — Contributor Guidance

## Before changing code
- Read the architecture documents under `docs/architecture`.
- Inspect Identity, Organization, Security, Partnership, Contract, Gamelan, Document, History and Sharia contracts before adding integrations.
- Verify artifact availability and public contracts; repository existence is not proof of publication.

## Ownership
- Governance owns governance frameworks, bodies, mandates, appointments, authority delegation, governance cases, deliberation, conflicts/recusals, decisions, resolutions and oversight.
- Identity and Organization own canonical subjects and organizational structures. Store typed references only.
- Security owns authentication, contextual authorization and enforcement. Governance business authority is a separate question.
- Gamelan owns workflow execution. Governance defines decision requirements and validates/records decisions.
- Document owns document storage and immutable versions. Governance stores evidence references and pinned provenance only.
- History owns historical knowledge/provenance; Security owns security audit. Do not build a generic audit platform.
- Sharia owns Sharia methodology/policy. A Sharia Council is an optional governance profile, never a mandatory default.

## Engineering
- Keep domain framework/transport/persistence free.
- Derive tenant and actor from trusted application context, never request-supplied authority claims.
- Enforce tenant isolation, effective dating, optimistic concurrency, idempotency and transactional outbox at application/adapter boundaries.
- Delegated authority cannot exceed the delegator's effective authority.
- A resolution is not proof that a downstream payment, posting, contract execution or operational action succeeded.
- Add tests for invariants and report only checks actually run.
- Do not merge PRs or make destructive changes without explicit authorization.
