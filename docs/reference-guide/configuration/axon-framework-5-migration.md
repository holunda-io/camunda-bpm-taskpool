# Axon Framework 5 migration

The migration targets open-source Axon Framework 5.4.3 and retains Spring-based
configuration, event-sourced aggregates and the existing projections. The current
checkpoint also upgrades Spring Boot to 4.2.0. OpenRewrite
has already run. Manual migration and verification are tracked in
`.axon4to5-migration/progress.md`; the complete build must pass before deployment.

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

Use the Axon Framework BOM version managed by Polyflow and matching Axon Spring
integration artifacts. Keep the aggregate-based event-storage layout and existing
event and tracking-token data. This migration does not introduce DCB or migrate
stored data. No saga or workflow configuration is needed.

Repository wiring, snapshot policies, event converters, upcasters and processor
configuration must be migrated to the Axon Framework 5 APIs; copying the old Axon
Framework 4 bean definitions is insufficient. Consult the progress file for
remaining work and validation status before upgrading a consuming application.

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

Commenting out upcasters removes their unresolved APIs from compilation; it
does not establish historic-event replay compatibility or complete the aggregate
migration. Other Framework 5 APIs still require adaptation.

Spring Boot 4.2.0 also manages Testcontainers 2, whose artifact names now carry
the `testcontainers-` prefix. The remaining old artifact names in the Liquibase,
JPA-view and Mongo-view POMs currently prevent the root Maven reactor from
loading. The Testcontainers dependencies and container imports need a separate
migration. See the [Testcontainers 2.0 release notes](https://github.com/testcontainers/testcontainers-java/releases/tag/2.0.0).
