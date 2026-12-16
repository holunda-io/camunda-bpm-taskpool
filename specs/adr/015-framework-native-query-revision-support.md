# ADR 015: Framework-native query revision support

- Name: ADR-015
- Status: Accepted
- Date: 2026-12-15

## Context

`axon-gateway-extension:2.1.0` was compiled against Axon Framework 4.9.4.
Its metadata helpers, response-type SPI and gateway superclass are incompatible
with the Framework 5.4.3 dependencies selected by Polyflow. These types prevent
query clients and revision-aware projections from compiling.
The caller authorized removing the dependency instead of waiting for an update.

## Decision

Remove the gateway extension from dependency management and the View API.
Use native Framework 5 messages and typed gateway methods. Provide
`RevisionValue`, `RevisionQueryParameters` and `QueryResponseMessages` under
`io.holunda.polyflow.view.query` for the functionality used by Polyflow's views.
Update JPA and simple-view usages to these shared helpers.

Keep the `projectionRevision` and `queryTimeout` metadata keys. Encode numeric
values as decimal strings for Framework 5 metadata; timeout values remain in
seconds. Missing or malformed revisions represent no revision.

`DataEntryQueryClient` sends ordinary queries without a revision requirement.
For a minimum revision it opens a native subscription query, checks the initial
response and updates, and completes on the first non-null result at or above
the requested revision. Completion, timeout and caller cancellation close the
subscription. The default revision wait is 30 seconds, configurable through the
client constructor and overridable by the per-query timeout.

Preserve `Optional` task-client results by wrapping the native gateway's
nullable response. Propagate query failures rather than returning an empty
optional.

Register only the current task query handlers. Deprecated `legacyQuery`
methods remain callable directly, but their duplicate `@QueryHandler`
annotations are removed because Framework 5 routes by query type rather than
the old response-type distinction.

Configure the simple view with `EventProcessorDefinition`, keeping the
`in-mem-processor` name, its handler namespace and a processor-local in-memory
token store. Replay resolves the named `StreamingEventProcessor` from its
module and awaits shutdown, reset and restart with a bounded timeout.

## Consequences

Consumers must update revision-helper imports from `io.holixon.axon.gateway.query`
to `io.holunda.polyflow.view.query`. No replacement classes are installed in the
external library's package. The external `RevisionAwareQueryGateway` is no
longer needed by `DataEntryQueryClient`; applications using unrelated extension
features must migrate those separately.

Revision requests and responses now use Framework 5 string metadata throughout.
Custom handlers should use native response/update messages to retain revision
metadata. Identity subscriptions receive a `DataEntry`, while collection
subscriptions receive `DataEntriesQueryResult`.

Focused tests cover metadata conversion, nullable messages, optional results,
revision filtering, timeout, cancellation, real query-bus dispatch, projection
updates and processor lifecycle ordering. Other Framework 5 migration work,
including historic-event upcasting, remains independent.
