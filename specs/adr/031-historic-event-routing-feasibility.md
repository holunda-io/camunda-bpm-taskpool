# ADR 031: Historic event compatibility needs a pre-routing boundary

- Name: ADR-031
- Status: Accepted
- Date: 2026-12-22

## Context

The caller approved an OSS compatibility feasibility spike while upcasters remain
disabled. The existing fixtures include a process-definition event whose historic
qualified name differs from the current event class.

## Decision

Record the executable result in LegacyEventRoutingSpikeTest. Native annotated
routing rejects the historic name before invoking conversion. Explicit test-only
name normalization makes the existing missing-payload JSON shape dispatch to the
current handler and materialize an empty payload. The tested conversion path calls
Converter.convert with the payload and target type; it does not carry the full
original event header into that invocation.

A production design must therefore normalize names before handler selection and
carry original type/version information into payload transformation, for example
through a dedicated internal envelope at the read boundary. EventConverter alone
has not been established as a complete replacement for the old upcaster chain.

## Consequences

The spike preserves message ID, timestamp, metadata and its explicit test revision
while exercising native dispatch. It uses revision "0" as a test marker, not a
verified mapping of stored unversioned events. It does not modify production
routing, restore upcasters or rewrite stored events.

Still required: native event-store and aggregate replay proof; mapping of stored
null revisions; all historical JSON transformations; safe XStream XML and Camunda
variable-map compatibility; tag/concurrency handling and unknown-version failure
behavior. The original commented fixtures remain available and uncounted as
passing tests. This is a feasibility finding, not historic-store readiness.
