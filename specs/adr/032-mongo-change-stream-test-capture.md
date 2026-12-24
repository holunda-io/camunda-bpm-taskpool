# ADR 032: Capture asynchronous Mongo updates without clearing in flight

- Name: ADR-032
- Status: Accepted
- Date: 2026-12-22

## Context

Mongo change-stream integration verification intermittently misses the deletion
update. The test captures Mockito invocations then clears them while another
thread may still emit updates, discarding calls between capture and clear. Its
preliminary wait checks any query type rather than the exact expected payload.

## Decision

Track the captured invocation count as scenario state and consume only new calls,
without clearing concurrent invocations. Await the actual expected query updates
with the existing predicates and field comparison, bounded to ten seconds.
Retain separate preliminary waits and all expected payload assertions.

## Consequences

The existing forty Mongo integration cases validate the asynchronous assertions.
No projection, processor, deletion or runtime subscription behavior changes.
