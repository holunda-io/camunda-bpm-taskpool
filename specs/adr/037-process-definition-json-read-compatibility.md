# ADR 037: Opt-in process-definition JSON read compatibility

- Name: ADR-037
- Status: Accepted
- Date: 2026-12-23

## Context

The caller approved continuing historic transformations after the legacy JPA
mapping in [ADR-036](./036-opt-in-legacy-event-jpa-mapping.md). The historic
process-definition registration name differs from the current handler name.
Conversion after handler selection cannot fix this routing mismatch.

## Decision

Provide an opt-in EventStorageEngine decorator in polyflow-taskpool-event for
process-definition registration JSON. On sourcing and streaming, recognize the
old name with the native missing-version sentinel 0.0.0, and the current name
with missing/first revisions. Materialize the current revision-two event using
an application-configured Jackson mapper, retaining existing payload values and
using its empty VariableMap default when absent. Preserve identifiers, timestamps,
metadata and all stream context, and retain the original read MessageType under
a dedicated context key. This is the type received from the native engine, not
a reconstruction of whether the stored revision was null, empty or explicit 0.0.0.

Expand read criteria for either process-definition name to include both aliases
before delegating. Preserve tags, sourcing strategy and stream position. Delegate
writes and token operations unchanged. Do not register an automatic Spring bean,
rename stored events, replace event-store mappings or re-enable the old chain.

Reject unsupported versions/legacy payload formats, malformed or ambiguous JSON,
and oversized historic payloads. Revision-two events using the current name
pass through. This initial boundary supports JSON, not XStream XML, other historic
event families, old snapshots or application-specific renamed types.

## Consequences

Applications explicitly wrap their mapped native engine before exposing it as
EventStorageEngine. The mapper must include Kotlin and the application's Polyflow
VariableMap configuration when stored payload maps are present. No default typing
or XStream deserialization is enabled by the adapter.

Native mapped-store tests must exercise the null-revision row, alias-filtered
sourcing/streaming, native annotated handler routing, source consistency markers,
tracking positions and unchanged stored bytes. Keep XML and remaining event
families disabled until their transformations and domain replay are independently
verified. Do not infer full historic-store readiness from this registration path.
