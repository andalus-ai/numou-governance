# Governance Participation Write History

## Ownership

Governance owns conflict declarations, recusals, their effective periods and their governance status. Security remains responsible for authentication and access authorization. The host integration supplies a command authorizer for administrative assessments and recusal administration.

## Command rules

- A conflict declaration and a self-recusal must be submitted by the actor named by the declaration.
- New conflicts start as DECLARED; authorized assessment may move DECLARED to CONFIRMED, RESOLVED or DISMISSED. CONFIRMED may move to RESOLVED or DISMISSED.
- New recusals start ACTIVE; authorized administration may move ACTIVE to WITHDRAWN or EXPIRED.
- Terminal statuses cannot be reopened. A new declaration is a new record.
- Status changes do not rewrite scope, subject, decision type, reason or effective dates.
- Every command is tenant-scoped and uses an expected revision. Stale revisions fail.

## Persistence

Migration V5 adds a revision to each current conflict/recusal row and creates append-only revision snapshot tables. Existing rows are backfilled as revision 1. Declaration creation and each status transition update the current row and append its complete snapshot in one database transaction. A failed snapshot insert rolls back the head update.

The revision table is an immutable status-history record, not a replacement for operational audit or long-term provenance owned by Numou History. Evidence documents remain in Numou Document.

## Application boundary

`GovernanceParticipationCommandService` enforces subject-self declaration and delegates administrative status changes to `GovernanceParticipationCommandAuthorizer`. The authorizer is an integration port: a deployment must connect it to its mandate/security policy before exposing administrative commands. No permissive default implementation is provided.
