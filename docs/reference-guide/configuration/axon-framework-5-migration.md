# Axon Framework 5 migration

The migration targets open-source Axon Framework 5.4.3 and retains Spring-based
configuration, event-sourced aggregates and the existing projections. Spring Boot
remains at the version selected in the parent POM, currently 3.5.16. OpenRewrite
has already run. Manual migration and verification are tracked in
`.axon4to5-migration/progress.md`; the complete build must pass before deployment.

For deferred capabilities, exclusions and deployment questions, see
[Exclusions and open questions](axon-framework-5-open-items.md). In particular,
historic-event compatibility and existing-token cutover remain unresolved.

## Event identities and versions

Events retain their fully qualified class names, JSON payloads and revision values.
Axon Framework 5 declares revisions through `@Event(version = "...")`.
Explicit event tags identify each aggregate stream:

| Tag key | Tag value |
| --- | --- |
| `DataEntryAggregate` | `dataIdentityString(entryType, entryId)` |
| `TaskAggregate` | Task ID |
| `ProcessDefinitionAggregate` | Process-definition ID |
| `ProcessInstanceAggregate` | Process-instance ID, including `sourceReference.instanceId` for variable changes |

Datapool and process-variable events derive the identifier through an annotated
method; callers continue constructing the same event payloads as before. Event
modules include `axon-eventsourcing` to make the tagging annotations available.

## Application configuration

### Query gateway extension removal

`axon-gateway-extension:2.1.0` has been removed because its public metadata and
response types require Axon Framework 4. Replace revision imports with
`io.holunda.polyflow.view.query.RevisionValue` and `RevisionQueryParameters`.
Use `QueryResponseMessages` in that package to create native query responses
and subscription updates with revision metadata. The metadata keys are
unchanged; numeric metadata values are now strings.

`DataEntryQueryClient` implements revision waits using native subscriptions,
including timeout and cancellation. See the [client configuration](../components/view-api-client.md#revision-aware-data-entry-queries).
Ordinary queries use Framework 5 response classes, without `ResponseTypes` or
`QueryResponseMessageResponseType` wrappers.

The simple view uses an `EventProcessorDefinition` named `in-mem-processor`,
selecting the `io.holunda.polyflow.view.simple` handler namespace and using its
own in-memory token store. Its replay helper waits for shutdown, reset and
restart in order, with a 30-second limit. This token store is not a global
replacement for persistent processors elsewhere in an application.

### Mongo processor token default

With Spring Boot auto-configuration, Mongo projections use a JPA-backed
`mongoViewTokenStore` by default. Supply JPA infrastructure, a driver and the
Framework 5 token schema, or override that exact bean name with a durable custom
store. A named override avoids requiring JPA solely for the Mongo view. The
qualified default does not suppress the generic token store for other processors.
See [Mongo token configuration](view-mongo.md#framework-5-processor-tokens) for
setup and [open items](axon-framework-5-open-items.md) for existing-token cutover.

### Engine-client property tests

Engine-client property binding does not require an event serializer bean or
Axon metrics configuration. Its context tests retain the Camunda and messaging
mocks while omitting the removed Framework 4 `Serializer`, `XStreamSerializer`
and `MetricsAutoConfiguration` declarations. This test setup does not configure
production event conversion or provide historic-event compatibility.

Do not add a separate `EventSink` mock to that context when Framework 5 already
provides an `EventStore`: both implement the sink interface and make event
gateway configuration ambiguous.

The engine-client property test supplies an `InMemoryTokenStore` for the event
processor started by its context. This is test-only infrastructure; production
applications still need token-store configuration suitable for their deployment.

In Kotlin, supply class-valued annotation arguments as Kotlin class literals:

```kotlin
@EventSourced(tagKey = "DataEntryAggregate", idType = String::class)
```

Do not append `.java` inside this annotation: it causes kapt to fail with
`Unsupported compile-time value CALL ... <get-java>`. Java API method arguments
that require a `Class` still use `::class.java`.

Use the Axon Framework BOM version managed by Polyflow and matching Axon Spring
integration artifacts. Keep the aggregate-based event-storage layout and existing
event and tracking-token data. This migration does not introduce DCB or migrate
stored data. No saga or workflow configuration is needed.

Repository wiring, snapshot policies, event converters, upcasters and processor
configuration use Framework 5 APIs where adapted; copying old Framework 4 bean
definitions is insufficient. Native repository, gateway and projection wiring
has focused verification, while upcasters remain disabled. Consult the
[open-items inventory](axon-framework-5-open-items.md) and consolidated progress
file before upgrading a consuming application.

## Open-source upcaster compatibility blocker

### Temporary migration state

Taskpool and Datapool upcaster implementations, chain factories, helpers and
their tests are currently **commented out**. Datapool's Spring upcaster import
and registration are also commented out. Their complete source and assertions
remain in place under `TODO(axon5-upcasters)` markers for restoration. There is
no configuration switch that re-enables them; they require a compatible
implementation first. The commented tests are not compiled or executed.

Historic event renames, XML repairs and missing-field transformations are
therefore unavailable. Do not rely on this checkpoint to replay historic
event stores. This temporary state lets other migration work proceed and does
not alter stored events or tracking tokens.

### Compatibility requirements for restoration

Axon Framework 5.4.3 does not contain `SingleEventUpcaster`,
`IntermediateEventRepresentation`, `SimpleSerializedType` or `EventUpcasterChain`.
OpenRewrite changed their package prefix from `serialization` to `conversion`,
but the resulting imports do not resolve. Adding `axon-conversion` cannot supply
these removed classes.

The documented successor is `EventTransformation`, supplied by
`io.axoniq.framework:axoniq-message-transformation`. This belongs to Axoniq
Framework rather than the selected open-source distribution. See the
[module catalog](https://docs.axoniq.io/axon-framework-reference/5.4/modules/)
and [upcaster migration guide](https://docs.axoniq.io/axon-framework-reference/5.4/migration/paths/upcasters/).

Polyflow needs more than an import replacement:

| Existing behavior | Compatibility that must be retained |
| --- | --- |
| Data-entry creation | Add `applicationName`, `type` and `name` with `unknown` values to legacy unversioned XML |
| Process-definition registration | Rename the historic fully qualified event type and XML root; support the JSON type rename; add an empty payload |
| Process-instance lifecycle | Add empty payload and correlation maps to older XML revisions |
| Task source references | Remove duplicate inherited XML elements marked with `defined-in` |
| Task attribute updates | Add missing payload and correlation maps |

The existing XML tests use XStream. A Jackson XML converter is not automatically
compatible with XStream XML, including Camunda variable-map type information.
The tests and original transformations remain commented in place pending a
verified replacement.

Staying on open-source Axon Framework therefore requires a separately designed
and tested compatibility implementation, potentially using the public
`EventConverter` SPI. This is not a provided replacement upcaster chain: the
implementation would need to select transformations by the original message
type and version, preserve type renames, and integrate with event-store reads
and handler conversion. Defaults alone have not been shown to preserve these
behaviors. No such adapter or stored-data rewrite is introduced by this change.
The later routing spike confirms that renamed events need normalization before
handler selection; the tested conversion call receives only payload and target
type. See the [feasibility findings](axon-framework-5-open-items.md) before
designing an adapter around the converter SPI.

Commenting out upcasters removes their unresolved APIs from compilation; it
does not establish historic-event replay compatibility or complete the aggregate
migration. It does not establish readiness to upgrade existing stores.

## Deferred Spring Boot upgrade

Spring Boot 4 remains separate work. Select a compatible Camunda engine/starter
and Boot version before changing the parent BOM; the earlier 4.2.0 selection
was not an agreed supported runtime combination. Jackson integration, modular
Boot configuration/test imports and downstream library compatibility need
assessment alongside the dependency changes.

The earlier attempt at Spring Boot 4.2.0 also requires migrating Testcontainers
dependencies and imports: Boot 4.2.0 manages Testcontainers 2, whose artifact
names carry the `testcontainers-` prefix. The earlier Boot 4.2.0 attempt failed
to load the Liquibase, JPA-view and Mongo-view POMs because they used the old
artifact names. See the [Testcontainers 2.0 release notes](https://github.com/testcontainers/testcontainers-java/releases/tag/2.0.0).

## Test configuration follow-ups

### Collector property-test configuration

Collector property contexts do not require an event serializer bean. When migrating custom collector
configuration tests to Framework 5, remove unused Framework 4 `Serializer`/`XStreamSerializer` test beans;
no stand-in converter is needed for property binding or mocked sender injection. This does not replace
runtime event-conversion configuration or establish compatibility with historic XML events.

### Engine-support smoke tests

`DefaultCommandGateway.builder()` is a Framework 4 API. Configuration smoke tests that only check sender
bean availability can supply a `CommandGateway` mock. Keep native gateway configuration in applications
that dispatch commands. When a Spring Boot JUnit test takes sender beans as method parameters, annotate
those parameters with `@Autowired` so Spring resolves them.

Engine-client integration tests that start the real streaming handlers must also
provide a `TokenStore`. A disposable test context can expose an
`InMemoryTokenStore` through the native `TokenStore` interface. Configure an
appropriate durable store in applications that need restart-safe processor positions;
the test-only store does not configure production persistence.
Import test infrastructure explicitly in the test that needs it. A token-store
bean on a component-scanned test application can collide with stores supplied by
other test contexts in the same package.

## JPA token schema

Framework 5 requires a non-null integer `MASK` column in `TOKEN_ENTRY`. Shared
Liquibase schema evolution adds it to fresh/empty token schemas for core and view.
Populated legacy stores require the separate, explicitly invoked
[JSON token upgrade](axon-framework-5-token-upgrade.md). It supports global,
gap-aware and configuration tokens with validated JSON shapes, plus absent tokens.
It preserves payloads/positions while computing segment masks and normalizing
declared class names. Unsupported formats/types and non-null owners block it.

Historic baseline variants and deployment cutover still require review. Clearing
checksums, setting all masks to zero or deleting tokens is not an upgrade procedure.
Read the [preflight lab](axon-framework-5-token-preflight.md) and
[remaining limitations](axon-framework-5-open-items.md) before using existing stores.

## JPA handler query updates

JPA event handlers receive `QueryUpdateEmitter` as a method parameter in Framework
5. Remove constructor injection of the emitter; native dispatch supplies an
emitter bound to the current processing context. Applications must not register
a singleton replacement merely to satisfy the old constructors. Direct callers
of the JPA handlers or `DataEntryEventHandler` must pass an emitter explicitly.

Tests that boot real gateways and processors need the runtime
`axon-spring-boot-starter` in test scope alongside the test starter. The test
starter supplies test utilities, not runtime auto-configuration. Configure the
revision client timeout through `DataEntryQueryClient`; removed
`axon-gateway.*` properties no longer configure it.

## Oracle provisioning test readiness

The Oracle XE fixture uses an explicitly named disposable database and waits for
a successful JDBC connection after the container's ready log. The fixture sets
the in-memory local listener to TCP loopback and requests service registration;
without it the listener advertised no services and provisioning failed with
`ORA-12514` before any changeset ran. JDBC readiness is bounded to two minutes and container startup
logs are retained. Production Oracle connection settings are unchanged.

JPA service test contexts pair their independent in-memory event streams with
context-local in-memory token stores. Sharing relational token rows between those
cached contexts allows processors for unrelated streams to compete for positions.
This test isolation does not change application defaults or verify durable token
recovery; that belongs in dedicated persistence tests.

Mongo change-stream integration assertions wait for the expected update payload,
not just any update of the same query type. Their capture helper retains concurrent
invocations and tracks how many have been consumed, avoiding loss when new updates
arrive during inspection. These are test synchronization changes only.

## Historic event-store storage boundary

The retained core Liquibase schema is not automatically mapped by the default
Framework 5.4.3 native JPA event engine. It uses `DOMAIN_EVENT_ENTRY`, whereas the
native engine expects its `AggregateEventEntry` entity layout. The executable
`LegacyEventStoreBoundaryTest` verifies this failure before conversion using the
actual H2 baseline and a synthetic row. It also verifies the native missing-version
resolver contract (`null`/empty becomes `0.0.0`).

Explicitly selected [legacy JPA mapping resources](axon-framework-5-legacy-event-store.md)
now bridge the retained storage layout. They preserve historic rows and leave
event transformation separate. Adding the dependency alone does not activate them.

First establish compatible aggregate sourcing, streaming and append concurrency
on the legacy schema; then restore pre-routing transformations. See the
[historic-event blockers](axon-framework-5-open-items.md)
and ADR-035 in the source repository. In-memory aggregate tests and fresh
projection databases do not exercise this storage contract.

## Process-definition JSON read adapter

An explicitly installed
[process-definition compatibility decorator](axon-framework-5-process-definition-compatibility.md)
now performs the old registration-name and missing/first-revision JSON conversion
before handler routing. It preserves original read headers in stream context and
leaves stored events unchanged. This restores one read path; it does not activate
the disabled upcaster chain, support old XML or establish complete domain replay.
