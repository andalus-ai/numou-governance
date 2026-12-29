# Authority Persistence Read Adapter

## Scope

This slice adds PostgreSQL read persistence for the existing `GovernanceAuthorityRepository` application port:

- Governance framework lookup.
- Mandate lookup.
- Appointment lookup.
- Authority assignment lookup including each returned delegated grant's complete ancestor chain within the framework.

It does not add write use cases or claim that the complete Governance model is persisted. Profile revisions remain in the V1 profile migration.

## Tenant isolation

All tables use tenant-scoped primary keys. Repository SQL always filters by tenant ID, and framework/mandate/assignment foreign keys include tenant ID. Tenant identity is supplied by the trusted application execution context, not accepted from user-controlled request fields.

## Delegation-chain loading

The authority assignment query begins with grants held by the requested actor and recursively follows `delegated_from_assignment_id` to its parent grant. The framework and tenant predicates are applied at every recursive step. The query has a hard depth bound as defense in depth; the domain `DelegationValidator` remains responsible for validating chain semantics, effective periods, outcome non-escalation, cycles and the configured policy depth.

The adapter deliberately returns inactive ancestors too. The evaluator needs to see them to reject a delegated grant whose parent is inactive; filtering them out would hide an invalid chain.

## Ownership boundaries

- Governance determines whether a mandate or authority assignment permits a decision.
- Security determines whether an actor may access the operation.
- Identity and Organization own canonical actor and organization records.
- Governance stores typed references only; it does not duplicate identity or organization master data.
- Workflow execution remains in Gamelan.

## Verification

PostgreSQL Testcontainers coverage exercises tenant-scoped framework/mandate/appointment reads and confirms delegated assignment queries return both the actor's grant and its parent while excluding other frameworks and tenants.