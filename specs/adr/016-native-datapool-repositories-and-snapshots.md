# ADR 016: Native Datapool repositories and snapshots

- Name: ADR-016
- Status: Accepted
- Date: 2026-12-15

## Context

Datapool still used Framework 4 repository builders, snapshot triggers and aggregate lifecycle APIs after OpenRewrite. Framework 5.4.3 uses managed entities, processing contexts and snapshot policies instead. The create-or-update handler and command handlers must share one repository registration.

## Decision

Register an explicit Spring-provided event-sourced entity module with native repository and command-handler lifecycle registrations. Keep the existing DataEntryAggregate event tag and both repository property values. Load or initialize managed entities within the command's processing context and append exactly one creation or update event.

Replace the count-based snapshot trigger with `SnapshotPolicy.afterEvents(snapshotThreshold)`. Supply an `InMemorySnapshotStore` unless the application provides another `SnapshotStore`, using a converter to copy mutable entity state. Configure field serialization on the aggregate so deletion state survives a snapshot round trip. Align shared Jackson annotations to 2.22, as required by the Jackson 3.2 converter, while retaining Boot 3.5.16 and Jackson 2 dependencies.

Port the first-event-only repository to the native entity lifecycle API. Only the first sourced event evolves its restored state; live events still evolve managed state. Consume the full source to preserve the event store's concurrency boundary. Do not use snapshots for this repository. Reject its combination with strict deletion because a first-event-only state cannot retain historical deletion flags.

Use Framework 5 `EntityNotFoundException` when a strict command targets a deleted data entry. Preserve the ability to recreate data through updates in lax mode. Upcasters remain temporarily disabled.

## Consequences

Open-source Framework 5.4.3 provides an in-memory snapshot store; snapshots are lost on restart and rebuilt through event replay. Existing event rows and tracking tokens are not modified. The first-event-only option no longer avoids reading the rest of the source, so its earlier read-performance benefit does not carry over. The Framework 4 custom repository builder and old snapshot/cache bean names are removed; consumers using those APIs must configure the native entity module and snapshot store instead.

Focused tests cover repeated upserts with both repository choices, native snapshot persistence, strict deletion after snapshot replay, aggregate command behavior and Jackson round trips. The Spring integration test covers actual module discovery and repeated command dispatch.
