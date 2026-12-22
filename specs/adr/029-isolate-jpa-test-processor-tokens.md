# ADR 029: Isolate JPA test processor tokens by event stream

- Name: ADR-029
- Status: Accepted
- Date: 2026-12-22

## Context

The full reactor reaches 82 JPA integration tests. Different cached Spring test
contexts share the same MariaDB token table but expose independent in-memory
event stores and identical processor names. Native processors compete for token
claims across those unrelated event streams, causing claim failures and a
revision-test setup timeout. Focused runs did not reliably expose the conflict.

## Decision

Supply a test-only InMemoryTokenStore in TestApplication, scoped by Spring to
each context alongside its in-memory EventStorageEngine. Preserve real native
processor dispatch and revision subscriptions. Allow up to ten seconds for the
setup revision assertion under parallel reactor load, retaining the exact state
and revision checks. Do not change production token-store selection or schema.

## Consequences

Service integration tests verify projection behavior without sharing stream
positions across unrelated contexts. JPA schema validation remains enabled, but
these tests do not prove durable token recovery; that requires separate native
store persistence tests. Verify the complete JPA integration suite and reactor.
