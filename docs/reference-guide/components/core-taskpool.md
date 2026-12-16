---

title: Taskpool Core
pageId: core-taskpool

---
### Purpose

The component is responsible for maintaining and storing the consistent state of the taskpool
core concepts:

* Task (represents a user task instance)
* Process Definition (represents a process definition)

The component receives all commands and emits events, if changes are performed on underlying entities.
The event stream is used to store all changes (purely event-sourced) and should be used by all other
parties interested in changes.

### Framework 5 repository wiring

Taskpool Core uses the repositories created by Spring discovery of its task, process-definition and
process-instance aggregates. Their event tags and string identifiers remain unchanged. The former manual
`taskAggregateRepository`, `processDefinitionAggregateRepository` and `processInstanceAggregateRepository`
bean factories are removed. Application extensions should obtain the native repository through
`StateManager.repository(entityType, String::class.java)` and use it within a `ProcessingContext`.

Task creation and definition registration may be submitted repeatedly for an existing identifier.
Process-variable changes may arrive before the process-instance start event. These external handlers load
or initialize managed state and append events in the command's processing context. Definition suspension,
activation and unregistration require an existing definition; otherwise they fail with Framework 5
`EntityNotFoundException`. Starting a process instance returns its identifier.

The event-store task filter keeps the existing
`polyflow.integration.collector.camunda.task.importer.task-filter-type=eventstore` setting. It accepts a
create command only when no task state exists, and rejects other engine commands. Reads use an explicit
native unit of work; event-store failures propagate rather than being treated as an absent task.

For custom integrations, `Repository<String, T>.loadOptional(id, context)` now returns
`CompletableFuture<Optional<T>>` containing entity state. Compose the future within the current unit of work.
No stored-event or tracking-token migration is performed by this wiring change.
