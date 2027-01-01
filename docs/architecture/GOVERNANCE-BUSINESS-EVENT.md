# Governance business event contract

## Canonical event

Governance publishes the immutable decision fact as:

- Event type: `governance.decision.recorded`
- Contract version: `1.0`
- Payload type: `GovernanceDecisionRecorded`
- Stable event identity: deterministic from the immutable decision ID

The event is a Numou `BusinessEvent`, not merely an internal domain notification. It is intended for external bounded-context consumers and must remain transport-neutral.

## Payload

The contract carries:

- `eventId`: stable event occurrence ID
- `tenantId`: Governance's existing tenant key for compatibility and traceability
- `subject`: typed reference to the governed object
- `decisionType`: mandate-defined decision type
- `decision`: immutable decision, including nature, result, rationale, revision and supersession reference
- `recordedBy`: actor reference
- `occurredAt`: the decision timestamp
- `correlationId`: business journey correlation

The envelope metadata separately carries the canonical Numou UUID tenant identity. Consumers must use envelope metadata for tenant isolation; the legacy payload tenant key is not a substitute for it.

## Reliability and transaction requirements

The event must be appended through Numou Reliability's `JdbcOutboxAppendPort` on the same caller-owned JDBC connection and transaction as:

1. the governance case transition to CLOSED;
2. the immutable governance decision insert; and
3. any other state that is part of that decision commit.

A failure to append must roll back the decision transaction. Governance must not publish directly to a broker, manage delivery retries, or own a competing relay.

The host must register `governance.decision.recorded` with the shared `EventTypeRegistry` before the relay can consume it. Unknown event types are permanent serialization failures, not transient delivery errors.

## Compatibility

The previous Governance-local outbox used the internal label `GovernanceDecisionRecorded` and a custom JSON shape. It is not the public event type. Migration must explicitly translate or drain existing unpublished rows before disabling that dispatcher. Consumers should migrate to the dotted event type and versioned envelope contract; no implicit event-type alias is promised.

## Ownership

- Governance owns the decision fact and payload semantics.
- Numou Event owns the envelope and event contract primitives.
- Numou Reliability owns durable append, leases, retries, dead-letter handling and relay.
- The host owns trusted tenant-key resolution and event-type registry composition.
- Consumers own their inbox/idempotency handling.
