# Council and Review Profiles

## Purpose

A governance body is configured through a versioned profile. A profile describes how
the body deliberates and which kinds of governance outputs it may produce. It does
not independently grant authority: the effective Mandate remains authoritative for
decision type, outcomes, validity and delegation.

## Profile kinds

- Board and executive committee
- General or advisory council
- Sharia council
- Technical review panel
- Risk committee
- Custom body profile

These are configurations of the shared Governance model, not separate engines or
repositories. Profile kind does not imply authority, membership, employment status,
or permission to approve a matter.

## Decision modes

- VOTING: quorum policy is required; outputs are formal approval/rejection or other
  permitted non-opinion governance outcomes.
- CONSENSUS: quorum policy is required; the host applies its consensus protocol and
  Governance records the resulting authorized outcome.
- ADVISORY: no voting quorum is configured; outputs are limited to opinion and
  recommendation, never binding approval/rejection/resolution.

The initial domain profile validates configuration compatibility. It does not yet
implement consensus calculation, attendance tracking, membership appointment,
reviewer assignment, or Sharia methodology.

## Sharia council boundary

SHARIA_COUNCIL is a profile kind only. Sharia methodology, evidence requirements,
screening and rulings remain owned by numou-sharia. Governance owns the body,
mandate, deliberation process and recorded governance outcome. An opinion from a
Sharia council is not automatically a binding business decision; a separate
authorized mandate and decision process must make it binding.

## Required runtime checks

Before a participant contributes, the host must enforce Security authorization and
Governance participation clearance. Before a body issues an outcome, the application
must validate the active profile, effective mandate, allowed outcome, case scope and
decision mode. Profile and mandate are separate constraints; neither can widen the
other. A profile change creates a new revision and must not rewrite prior decisions.

## Explicit exclusions

No second workflow engine, identity/membership registry, authorization engine,
document repository, audit platform, Sharia rules engine or operational executor
is introduced. Gamelan executes workflow; Organization owns organization membership;
Security owns access authorization; Document owns evidence; numou-sharia owns Sharia
methodology.