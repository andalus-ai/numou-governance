# Delegation, Conflict of Interest and Recusal

## Delegation
A delegated assignment references its immediate delegator assignment. The complete chain is validated at the time of evaluation:
- Every link exists, is active and is effective at the requested instant.
- Framework and decision type remain identical through the chain.
- Every child outcome set is a subset of its parent's outcome set.
- Every child validity interval is contained by its parent's interval.
- Self-delegation, cycles and chains beyond the configured maximum depth are rejected.
- A chain must terminate at an effective direct assignment.

Delegation is non-escalating by construction. A delegated assignment is not accepted merely because its own dates and scope look valid. Root assignment provenance and appointment linkage will be strengthened with the decision/case lifecycle in M3.

## Conflict of interest
A conflict declaration is scoped optionally to a governed subject, decision type and governance case. DECLARED and CONFIRMED conflicts block participation while effective. RESOLVED and DISMISSED declarations do not block participation. Evidence files remain owned by Document.

## Recusal
A recusal is an explicit participation prohibition, scoped optionally to a case, governed subject and decision type. An active matching recusal blocks participation even if no conflict declaration exists. A withdrawn or expired recusal does not block participation.

## Separate checks
- Security authorization determines whether the actor may access the operation.
- Governance authority determines whether the actor has a mandate to decide.
- Participation eligibility determines whether the actor may participate in this case, given conflicts and recusals.

All three are separate. The M2 evaluator implements participation eligibility; callers must not infer access authorization or business authority from that result.
