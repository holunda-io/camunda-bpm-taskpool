# ADR 011: Axon Framework 5 migration

- Name: ADR-011
- Status: Accepted
- Date: 2026-12-15

## Context

OpenRewrite has updated this project from Axon Framework 4 to Axon Framework 5.4.3.
The generated changes require manual adaptation and behavioral verification.

## Decision

Keep the existing aggregate, command-handler, projection, and Spring configuration
architecture on the open-source Axon Framework. Do not introduce DCB or workflows.
There are no application sagas to migrate.

Preserve event class names, revisions, payloads, aggregate types and identifiers.
Use explicit event tags with the existing aggregate type as the key. Datapool tags
use `dataIdentityString(entryType, entryId)`; process-variable events use the source
reference's instance ID. Derive these values in annotated methods so event JSON
does not acquire additional properties.

Keep legacy event storage and tracking-token data untouched. Migrate code and
configuration incrementally and record unresolved prerequisites in the migration
progress file. Existing tests must retain their behavioral assertions.

Keep the open-source distribution after assessing the upcaster compatibility
blocker. Do not add the Axoniq message-transformation module or drop legacy
XML/JSON support to make compilation pass. Any custom replacement for the
removed upcaster APIs requires its own design and replay tests.

[ADR-012](./012-temporarily-disable-legacy-upcasters.md) temporarily supersedes
the requirement to keep these transformations active while migration continues;
their source and assertions remain commented in place for restoration.

## Consequences

The event modules depend on `axon-eventsourcing` for event-tag annotations.
Applications need the matching Axon Framework 5 dependencies and Spring wiring.
An incomplete migration must not be presented as deployable. Custom repositories,
snapshotting, converters, upcasters, gateways and processors require verification
against the selected release before the project can pass its complete build.
