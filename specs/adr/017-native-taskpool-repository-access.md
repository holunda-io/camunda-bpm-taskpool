# ADR 017: Native Taskpool repository access

- Name: ADR-017
- Status: Accepted
- Date: 2026-12-16

## Context

Taskpool Core still used Framework 4 repository builders, aggregate wrappers and implicit units of work after OpenRewrite. External command handlers allowed repeated task creation and definition registration, and accepted process-variable changes before an instance-start event. The event-store importer filter also depended on these removed APIs.

## Decision

Use the repositories registered by Framework 5 Spring discovery of the existing `@EventSourced` aggregates. Remove the manual Framework 4 repository bean factories. Keep aggregate tag keys and string identifiers unchanged.

Resolve repositories through `StateManager`. External command handlers receive `ProcessingContext` and `EventAppender`, await native managed-entity loading and return its completion future. On an empty load, the create-or-update paths use an empty aggregate to emit the first event; the managed repository subscription reconstructs the tracked state from that event. Add native `@EntityCreator` constructors for sourcing. Definition suspension, activation and unregistration require existing state and fail with `EntityNotFoundException` when it is missing.

Replace the process-instance command constructor with a static command handler that appends the same started event and returns the instance identifier. Preserve repeated task creation, repeated definition registration and variable-first process instances.

Run the event-store task filter in an explicit native unit of work. Make `loadOptional(id, context)` an asynchronous extension on `Repository<String, T>` returning optional entity state. Only absence yields an empty optional; storage failures propagate. Continue accepting only create commands for tasks absent from the event store.

Port tests to native event-bus subscriptions, gateway calls and explicit managed-state assertions. Remove obsolete XStream serializer setup from the Spring test application and provide in-memory event and token stores through their interfaces.

## Consequences

The Spring configuration style and event-sourced architecture remain in place. No stored events, tracking tokens, upcasters or sagas are changed. Consumers of the removed manual repository beans must use native repository lookup. Consumers of `loadOptional` must pass a processing context and compose its returned future.

Automated coverage includes aggregate command rules, restored task state, repeated external commands, variable-first creation, missing-definition rejection and event-store filtering, including storage errors.
