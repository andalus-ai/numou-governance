# Governance Foundation

## Purpose
Governance defines who may deliberate, recommend, review, approve or adopt a binding decision for a governed subject, within which scope and limits, and during which effective period.

## Core concepts
- **Framework**: versioned governance configuration applicable to a governed subject.
- **Body**: board, council, committee or other collective authority/review body.
- **Mandate**: versioned grant defining subject scope, decision types, permitted outcomes, limits and required controls.
- **Appointment**: time-bounded membership/office reference for a canonical subject.
- **Authority assignment**: individual or collective authority grant, optionally delegated and constrained.
- **Decision**: immutable record of an evaluated governance outcome.
- **Resolution**: formal adoption of an outcome where the mandate requires a binding instrument.

## Authority is not access
Security decides whether an actor may access an application resource or invoke an operation. Governance decides whether the actor/body holds business authority to make the requested decision. Both checks may be required; neither substitutes for the other.

## First milestone
The domain module implements typed references and effective-dated authority evaluation. Application orchestration, persistence, API, event delivery and workflow integration are later increments and are not implied by these contracts.
