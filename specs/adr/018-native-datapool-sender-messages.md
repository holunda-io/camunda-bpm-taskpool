# ADR 018: Native Datapool sender messages and outcomes

- Name: ADR-018
- Status: Accepted
- Date: 2026-12-16

## Context

Datapool Sender still used removed Framework 4 message factories, generic command result types and callback-based gateway dispatch. Framework 5.4.3 uses explicit message types and future-based command outcomes. Transaction-aware buffering must retain its existing delivery phases and cleanup behavior.

## Decision

Create native `GenericCommandMessage` instances using the annotation-based message type resolver. Preserve command payloads and string metadata. Reject null metadata values, which the native command-message constructor cannot represent. Remove the unused generic type parameter from sender `send(CommandMessage)` methods and use native message identifier and type accessors.

Compose gateway result futures to dispatch commands sequentially. Invoke the success handler with the sent message and a native non-generic `CommandResultMessage`, retaining response identity, payload and metadata. Invoke the error handler with the sent message and the `Throwable` supplied by the failed future. Continue dispatching later commands after a failed command result. Keep an immediate first-dispatch failure visible to the caller, including a surrounding transaction. Keep the global and per-entry enable flags.

Keep transaction synchronization timing: dispatch before commit when `send-within-transaction=true`, otherwise after commit. Clear buffered commands and registration state after transaction completion, including rollback.

## Consequences

Custom `CommandErrorHandler` and `DataEntryCommandErrorHandler` implementations must now accept `Throwable` as their second argument. Success handler result messages no longer have a generic payload parameter; use native payload accessors. Custom sender overrides use `send(command: CommandMessage)` without a method type parameter. No sender properties, stored events, tracking tokens, upcasters or sagas are changed.

Tests cover metadata and message types for change/delete/anonymize commands, disabled sending, sequential success/failure callbacks, both transaction delivery phases, rollback, thread reuse and immediate dispatch failures.
