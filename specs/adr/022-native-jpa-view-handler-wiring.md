# ADR 022: Native JPA view handler wiring

- Name: ADR-022
- Status: Accepted
- Date: 2026-12-17

## Context

JPA view annotation processing failed because the timestamp annotation still used its Framework 4 package and entity scanning referenced an unavailable dead-letter entity. After those failures were removed, integration test compilation exposed generic query-update messages and old event publishing APIs.

The selected open-source Framework 5.4.3 artifacts contain `TokenEntry` but no `DeadLetterEntry`. The documented DLQ implementation is in the separate Axoniq dead-letter-queue module. No DLQ bean, enqueue policy or enabling property is configured in this repository.

## Decision

Use `org.axonframework.messaging.eventhandling.annotation.Timestamp` for created/updated data-entry handlers and the test facade. Keep projection and token entity scanning; remove the stale reference to the unavailable DLQ entity. Retain the Liquibase deployment masters, existing dead-letter table definitions and stored rows unchanged. Do not introduce the Axoniq distribution or claim active DLQ support in the open-source configuration.

Remove obsolete XStream serializer and unused saga-store wiring from the JPA integration test application. Expose its in-memory event storage through the native interface.

Port query and subscription assertions to native non-generic messages and explicit typed payload reads, preserving assertions. Publish revision-test events with explicit message types and metadata inside a native unit of work. Keep database-specific integration profiles intact.

## Consequences

The JPA view compiles with the selected Framework 5 dependencies. Native handler tests verify message timestamps and revision metadata reach projection state and that older events do not overwrite newer state. Existing unit and query-update tests retain their coverage.

The retained dead-letter table is not an active DLQ. Applications requiring queueing or replay of existing dead letters need a separately supported DLQ implementation and compatibility assessment. No stored events, token data, DLQ data, schema migrations or upcasters are modified by this change.

See the [Framework 5 module catalog](https://docs.axoniq.io/axon-framework-reference/5.4/modules/) and [DLQ migration guide](https://docs.axoniq.io/axon-framework-reference/5.4/migration/paths/dlq/) for the separate module and schema differences.
