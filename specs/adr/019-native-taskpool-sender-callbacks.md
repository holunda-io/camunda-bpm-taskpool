# ADR 019: Native Taskpool sender callbacks

- Name: ADR-019
- Status: Accepted
- Date: 2026-12-16

## Context

Taskpool Sender still dispatched commands through Framework 4 gateway callbacks and used generic, exceptional command result messages. Framework 5.4.3 represents command outcomes with result futures and reports failures as exceptions.

## Decision

Apply the same native gateway contract as Datapool Sender (ADR-018) within Taskpool Sender. Construct native command messages for raw payloads and preserve existing message envelopes. Compose result futures to maintain dispatch order, invoking callbacks before sending the next command. Continue after a failed command result while keeping an immediate first-dispatch exception visible to the caller.

Use non-generic `CommandResultMessage` for success callbacks and `Throwable` for error callbacks. Preserve successful response payloads, identifiers and metadata. Retain the global sender enable flag and the existing logging message codes.

Replace callback-based gateway tests with controlled native result futures. Remove obsolete serializer setup from configuration tests, and restrict the properties test application to property binding. Keep transaction accumulation and configured commit phases unchanged.

## Consequences

Custom `CommandErrorHandler` implementations and `LoggingTaskCommandErrorHandler` overrides now accept `Throwable` as their second argument. Success handler implementations remove their result-message type parameter. Existing sender properties and accumulation behavior remain intact. Stored events, tokens, upcasters and sagas are unchanged.

Tests cover ordered task command dispatch, success and failure callbacks, response metadata, disabled and empty lists, immediate dispatch failures, property binding and transaction completion/rollback cleanup.
