# Governance Tenant Identity Boundary

## Decision

Governance retains its existing tenant key as the persistence and compatibility
key. Shared Numou platform infrastructure uses the canonical UUID
`TenantId`. The relationship is explicit and resolved by the host tenancy
boundary; Governance does not manufacture or infer platform tenant identity.

## Contract

- `GovernanceExecutionContext.tenantId` remains the trusted Governance tenant
  key. It is not accepted from an untrusted request body.
- `GovernanceTenantIdentityResolver` resolves that key to a
  `GovernanceTenantIdentity` containing both the unchanged Governance key and
  canonical platform UUID.
- The resolver is implemented by the host using its authoritative tenant or
  identity registry.
- Unknown, disabled, ambiguous or unmapped tenants fail closed.
- No fallback to `UUID.fromString`, hashing, truncation, namespace UUID
  generation, tenant name, or other deterministic derivation is permitted.
- The mapping must be stable for the lifetime of the tenant. Tenant merges or
  identity corrections require an explicit governed migration, not an
  opportunistic remap during event publication.

## Transactional event integration

When Governance publishes through Numou's shared reliability outbox, the
resolved canonical UUID is written to the shared event envelope's
`EventMetadata.tenantId`. The existing Governance tenant key continues to
scope Governance-owned tables and repository predicates.

The resolver must run before opening or mutating the business transaction.
The resolved identity is then held for the entire operation. The persistence
adapter must verify that the resolved Governance key equals the transaction's
trusted Governance tenant key before appending any event. It must never use a
tenant UUID supplied independently by a request or event payload.

The shared outbox append must use the same caller-owned JDBC connection and
transaction as the Governance aggregate update. A separate transaction,
after-commit callback, or broker publish in the command path is not an
acceptable substitute.

## Ownership boundaries

- Identity/Tenancy owns the canonical tenant registry and mapping.
- Governance owns its domain records and Governance tenant-scoped persistence.
- Numou Reliability owns shared outbox storage, leasing, retries and relay.
- Numou Event owns the versioned business-event envelope and serialization.
- Governance does not create a parallel tenant registry or a second general
  event-delivery platform.

## Migration strategy

This is an additive compatibility boundary. Existing Governance tenant keys
and stored records are not rewritten. Hosts can implement the resolver against
their current tenant registry and introduce canonical UUID mapping without a
big-bang database migration.

A future migration may change Governance's physical tenant columns to UUID
only when all deployed tenant keys have an authoritative one-to-one mapping,
the migration has an audited backfill, and rollback/dual-read behavior is
defined. Until then, both identities remain explicit.
