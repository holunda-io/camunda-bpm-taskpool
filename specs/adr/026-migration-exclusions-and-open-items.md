# ADR 026: Record migration exclusions and unresolved deployment prerequisites

- Name: ADR-026
- Status: Accepted
- Date: 2026-12-18

## Context

Incremental Framework 5 fixes and passing focused tests can obscure deferred
capabilities and production cutover questions. The caller requested a consolidated
record, particularly for upcasters and token stores.

## Decision

Publish a navigable exclusions and open-items page beside the migration guide.
Separate scope decisions, unavailable capabilities, unresolved application
choices, and incomplete verification. This records existing decisions without
expanding implementation scope or marking deferred work complete.

Retain the decisions in ADR-011/012 (OSS distribution, no architectural redesign,
upcasters temporarily disabled), ADR-016 (snapshots and first-event-only limits),
ADR-022 (DLQ boundary), ADR-023 (application-provided durable Mongo tokens), and
ADR-024 (fresh baseline versus existing token upgrade).

Explicitly distinguish the resolved named TokenStore contract from unresolved
backend selection, durability verification and historic token cutover. Record
JPA mask population and checksum handling separately. Record the Oracle failure
and absence of complete reactor verification without treating them as exclusions
from the required checks.

## Consequences

The user-facing page gives each deferred capability its current behavior,
consequences and next decision or verification requirement. Passing focused tests
does not establish historic-event replay compatibility or deployment readiness.
No code, dependencies, schemas, stored data or test exclusions change.

See [Exclusions and open questions](../../docs/reference-guide/configuration/axon-framework-5-open-items.md).

## Consolidation follow-up (2026-12-21)

Replace the stale initial recipe queue in the progress entry point with a
consolidated implementation, verification and remaining-work summary. Preserve
the original chronological record in a linked history file. Label prior focused
passes as recorded evidence, not a fresh build of the current tree. Add a short
capability/status table to the user-facing inventory and separate Boot upgrade,
test configuration and JPA topics from upcaster restoration in the main guide.
