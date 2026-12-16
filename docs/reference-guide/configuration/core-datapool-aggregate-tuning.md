## Core Datapool Aggregate Tuning

Datapool uses the DDD Aggregate pattern and follows the CQRS/ES style. The event-sourced aggregate
replays events to restore its identity and deletion state. The following options are available.

### Configuration properties

| Property (prefixed by `polyflow.core.data-entry`) | Description                                                                                                                                                                                        | Value  | Example | 
|---------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------|---------|
| `snapshot-threshold`                              | Event threshold for creating a snapshot of the data-entry aggregate                                                                                                                                | Int    | 5       |
| `event-sourcing-repository-type`                  | The full-qualified class name of the repository. `org.axonframework.eventsourcing.EventSourcingRepository` or `io.holunda.polyflow.datapool.core.repository.FirstEventOnlyEventSourcingRepository` | String |         |
| `deletion-strategy`                               | Controls how the deletion of data entries is handled. Valid values are `lax` (default) and `strict`. See deletion strategy section below.                                                          | String | strict  |

### Event-sourcing repository

By default, Axon Framework provides an `EventSourcingRepository` for every aggregate. This repository supports
loading from snapshots and loads the latest snapshot and all events that occurred after it. Alternatively, set
the repository to `io.holunda.polyflow.datapool.core.repository.FirstEventOnlyEventSourcingRepository`. This repository loads
only evolves restored state from the first event and does not create snapshots. In Framework 5.4.3,
it must still consume the full source for concurrency checks; it does not retain the old read-performance
optimization. This option supports only lax deletion. Combining it with strict deletion fails configuration.

The standard repository uses native `SnapshotPolicy.afterEvents(snapshot-threshold)` with the default
threshold of five events. Polyflow supplies a converter-backed `InMemorySnapshotStore` unless the application
provides a `SnapshotStore` bean. Snapshots are temporary and disappear when the process restarts; the event
history remains authoritative and rebuilds aggregate state. The selected open-source Framework 5.4.3 release
does not include a persistent snapshot store.

Framework 4 repository builders and the `dataEntrySnapshotter`, `dataEntryCache` and
`dataEntryEventSourcingRepository` bean customizations are replaced by native entity-module wiring.
Applications can supply their own `SnapshotStore`; the two existing repository property values remain valid.

### Deletion strategy

Data entries can be marked as deleted. When set to `strict`, no updates can be sent to a deleted data entry; otherwise, an update restores it. Strict commands against a deleted entry fail with Framework 5
`EntityNotFoundException`.
