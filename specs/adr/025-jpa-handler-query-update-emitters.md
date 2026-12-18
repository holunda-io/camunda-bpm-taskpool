# ADR 025: Contextual query update emitters in JPA handlers

- Name: ADR-025
- Status: Accepted
- Date: 2026-12-18

## Context

Full JPA integration contexts fail because Framework 5 does not expose a singleton
`QueryUpdateEmitter` for constructor injection. Native emitters belong to the
handler's processing context so that updates follow its lifecycle.

## Decision

Remove emitter constructor dependencies from the four JPA projection services.
Accept a native `QueryUpdateEmitter` on event handlers and pass it through update
helpers. Extend the JPA-local `DataEntryEventHandler` contract and transactional
test facade accordingly. Direct handler tests supply an explicit mock emitter;
native dispatch tests exercise framework parameter resolution.

Add the runtime Axon Spring Boot starter in test scope: the test starter alone
does not include runtime auto-configuration. Configure the revision client
timeout explicitly instead of retaining removed gateway-extension properties.

Do not create a global emitter or mock production query infrastructure. Preserve
projection updates, query predicates and revision metadata. This migration does
not itself implement revision-aware gateway waiting behavior.

## Consequences

Consumers directly invoking these handlers must supply an emitter. Framework
message dispatch supplies it automatically. Database schemas and stored data are
unchanged. Unit and database integration tests verify wiring and behavior.
