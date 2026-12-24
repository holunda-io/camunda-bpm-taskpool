# Historic process-definition JSON

`polyflow-taskpool-event` provides an opt-in
`ProcessDefinitionCompatibilityStorageEngine` for historic
`ProcessDefinitionRegisteredEvent` JSON. It transforms reads before native handler
selection, allowing the historic event name to reach the current event handler.
It does not reactivate the commented Framework 4 upcaster chain.

## Configure the read boundary

First configure a compatible event store, including the
[legacy JPA mapping](axon-framework-5-legacy-event-store.md) when using the retained
Polyflow database layout. Wrap that engine in the same factory that constructs
your application's `EventStorageEngine`:

```kotlin
import io.holunda.camunda.taskpool.compatibility.ProcessDefinitionCompatibilityStorageEngine

val eventStorageEngine = ProcessDefinitionCompatibilityStorageEngine(
  mappedNativeEngine,
  payloadObjectMapper
)
```

Expose the wrapped instance as the application storage engine. The dependency
does not register a Spring bean or change an existing store automatically.
`mappedNativeEngine` is the underlying native engine your application constructs;
the wrapper does not supply JPA, a datasource or the storage mapping.

Supply the configured application Jackson mapper with Kotlin support. Historic
non-empty `payload` maps also require Polyflow's Camunda `VariableMap` mapping,
such as the configuration from `polyflow-bus-jackson`'s
`configurePolyflowJacksonObjectMapper()`. Configure modules before constructing
the adapter: it copies the mapper and creates a strict reader. Jackson core,
databind and annotations are now runtime dependencies of the event module.
The adapter does not enable default typing or deserialize XStream XML.

## Supported histories

| Native read type and revision | Behavior |
| --- | --- |
| `io.holunda.camunda.taskpool.api.task.ProcessDefinitionRegisteredEvent`, `0.0.0` | Deserialize JSON, rename to the current process-definition package and emit revision `2`. |
| Current `...api.process.definition.ProcessDefinitionRegisteredEvent`, `0.0.0` or `1` | Deserialize JSON and emit revision `2`. |
| Current registration name, revision `2` | Pass the message through unchanged; normal application conversion handles its payload. |
| Recognized registration name with another revision | Fail explicitly. |
| Historic XML, malformed/ambiguous JSON or historic payload exceeding one MiB | Fail explicitly. |
| Other event names | Pass through; no compatibility is supplied for them. |

`0.0.0` is the native reader's sentinel for null/empty stored revisions. The adapter
cannot recover whether that sentinel came from null, empty text or an explicit
stored `0.0.0`. It does not interpret the earlier spike's artificial revision `0`
as an unversioned event. Explicit future revisions are not treated as revision 1.

Missing `payload` uses the event's empty Camunda `VariableMap` default. Existing
payload values, candidate starters and registration attributes are retained via
the configured mapper. Unknown JSON properties, duplicate keys and trailing JSON
are rejected rather than silently discarded. Failure messages omit payload values.

Transformed historic messages carry the current typed event object; original
serialized bytes remain in the store. The transformed message keeps its identifier,
timestamp and metadata, including
null metadata values. The stream entry retains its original context, aggregate
resources, source consistency marker and tracking token. The original **native
read** `MessageType` is available on transformed entries through:

```kotlin
entry.getResource(ProcessDefinitionCompatibilityStorageEngine.ORIGINAL_MESSAGE_TYPE)
```

This context resource is not added to business metadata or stored back into the
database. It describes the read header, not the original nullable database column.

## Selection, writes and verification

Read criteria mentioning either registration name are expanded to include both
names **before** querying the delegate. This allows type-filtered streaming to
find old-name rows. Tags, source strategy and stream position stay unchanged.
Either name acts as a read alias for this registration family. Unfiltered reads
stay unfiltered. Writes, append conditions and token operations are delegated;
new events should use the current application event class and revision.

Verification on 2026-12-23: 15 event-module unit tests, 29 Liquibase unit tests,
all 26 integration tests across five databases, and Detekt for both changed
modules passed. The full integration reactor has not been rerun for this adapter.

Tests exercise null-revision rows in the retained JPA schema, alias-filtered
sourcing/streaming, native annotated handler dispatch, source markers, append and
stale-append behavior, streaming resume and unchanged stored payload/metadata
bytes. Current verification uses synthetic JSON and native handler dispatch; it
does not establish full managed domain-aggregate replay of all historical data.

From the repository root:

```shell
./mvnw -pl integration/common/liquibase -am test
./mvnw -pl integration/common/liquibase -am \
  integration-test failsafe:verify -Pitest
```

This is one restored JSON path. XML, the remaining Taskpool/Datapool upcasters,
legacy snapshots, application-specific event names and complete domain replay
remain open. Current revision-two pass-through does not make old XML payloads
readable. See [remaining migration work](axon-framework-5-open-items.md) and
ADR-037 in the source repository. Rehearse on a consistent deployment copy before
using historic stores; no event rewrite or automatic processor reset is provided.
