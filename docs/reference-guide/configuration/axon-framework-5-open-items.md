# Axon Framework 5: exclusions and open questions

Status updated on **2026-12-23**. This records the agreed migration boundary and the
remaining work; it does not establish production upgrade readiness. See the
[migration guide](axon-framework-5-migration.md) for implemented API changes.

## At a glance

| Item | Current limitation or decision |
| --- | --- |
| Historic events | Opt-in legacy JPA storage mappings are verified on five databases. A JSON registration read adapter is available for process definitions. The old chain remains disabled; XML, other families and full domain replay remain open. |
| Mongo tokens | Overridable JPA default is implemented and tested; old-token cutover remains open. |
| Existing JPA tokens | Opt-in JSON subset upgrade implemented; XML/Java, composite tokens, deployment history and end-to-end cutover remain open. |
| Snapshots | Default storage is in memory; durable storage and legacy snapshot compatibility are unverified. |
| DLQ | No active implementation or replay support is configured; existing tables are retained. |
| First-event-only repository | Reads the full source; old read optimization, snapshots and strict deletion are unsupported for this option. |
| Separate scope | Boot 4, licensed modules, DCB/workflow redesign and automatic data migration are deferred or excluded. No sagas exist to migrate. |
| Verification | Full integration reactor passed with the JSON token upgrade on 2026-12-23; production token cutover and historic replay remain unverified. |

## Agreed scope exclusions

| Topic | Decision for this migration |
| --- | --- |
| Distribution | Polyflow keeps OSS Framework 5.4.3 and adds no licensed modules. Applications may supply compatible licensed token stores. |
| Architecture | Keep Spring configuration, event-sourced entities and projections. No DCB redesign. |
| Sagas and workflows | There are no application sagas. No saga migration or workflow replacement is needed. |
| Spring Boot 4 | Defer the attempted Boot 4.2.0 upgrade. The parent currently selects Boot 3.5.16. |
| Stored data | Do not automatically rewrite events, move tokens, delete token rows, reset processors or rebuild projections as part of the code migration. |
| Legacy gateway extension | Remove `axon-gateway-extension:2.1.0`; its Framework 4 types are incompatible. Native Polyflow revision helpers replace it. This dependency decision is resolved, not awaiting a new release. |

## Deferred capabilities and unresolved decisions

### Upcasters and historic events — blocked

**Current state:** Taskpool and Datapool upcasters, helpers, chain factories and
associated tests are commented out under `TODO(axon5-upcasters)`. Datapool
registration is disabled too. There is no switch to turn them back on, and
commented tests do not count as passing.

**Restored incrementally:** an opt-in
[process-definition JSON adapter](axon-framework-5-process-definition-compatibility.md)
now normalizes the old registration name and missing/first revisions before
native routing. It retains original read type/revision in stream context and
preserves stored rows. This does not reactivate the old chain.

**Unavailable behavior:** the other historic event-type renames, XStream XML repairs,
missing-field defaults and older payload/correlation transformations. Current
JSON event tests do not establish that historic XML or old JSON revisions can
be read or replayed.

**Open question:** how to restore those transformations while retaining OSS
5.4.3? The documented `EventTransformation` successor belongs to a separate
Axoniq module. A read-side OSS storage-engine decorator now implements the process-definition
registration JSON path. The remaining transformations and full domain replay
are still unimplemented/unverified.

**Before using historic stores:** agree a compatibility design, restore every
transformation, and run historic XML/JSON fixtures and event-store replay tests.
Retain event identities, versions and Camunda variable-map semantics. Do not
assume that substituting Jackson XML for XStream preserves its wire format.

**Storage prerequisite (verified 2026-12-23):** the retained relational baseline
uses `DOMAIN_EVENT_ENTRY`; the unmodified native Framework 5.4.3 JPA engine
queries `AggregateEventEntry` with different column names. A regression against
the actual H2 baseline fails before payload conversion. Applications using this
combination need a tested legacy mapping or reader adapter before upcasting can
restore historic reads. A custom application storage engine may already handle
this; verify its schema contract independently. Naming conventions alone do not
supply the mapping. Opt-in [legacy JPA mapping resources](axon-framework-5-legacy-event-store.md)
now provide the retained storage layout without rewriting historic rows. They are
not activated by dependency installation alone. Historic names/payloads still need
pre-routing transformations. The JSON registration adapter supplies one path;
the mapping itself does not restore upcasters.

The native `EventTypeResolver.DEFAULT` maps null/empty stored revisions to
`0.0.0`, preserving explicit versions. This contract is tested separately; it is
distinct from payload transformation. The mapped-reader tests exercise a stored
null revision. Version `0` in the earlier routing
spike was an artificial marker. See ADR-035 in the source repository.

Decision: ADR-012 (`specs/adr/012-temporarily-disable-legacy-upcasters.md` in the source repository).
The [migration guide](axon-framework-5-migration.md#open-source-upcaster-compatibility-blocker)
lists the individual transformations.

### Mongo TokenStore — overridable JPA default implemented, cutover unresolved

Spring Boot auto-configuration now supplies a JPA-backed `mongoViewTokenStore`.
The consuming application supplies JPA infrastructure, its JDBC driver and the
Framework 5 token schema. A bean with that exact name overrides the default;
with an override, JPA is not required solely for the Mongo view. The default does
not replace the generic store used by other processors. The known
`InMemoryTokenStore` remains rejected.

An application can supply a compatible licensed Mongo implementation. It must
align its Framework/distribution dependencies and verify that implementation;
the override tests do not establish interoperability with a licensed release.
See [processor token configuration](view-mongo.md#framework-5-processor-tokens)
for dependencies and examples. Decision: ADR-027 supersedes ADR-023's requirement
that every application supply its own store.

**Still open:** old `tracking-tokens` documents are not read or moved by the JPA
default. Keeping processor name `io.holunda.camunda.taskpool.view.mongo.service`
does not transfer positions. Inspect old tokens and establish compatible positions
or an explicitly assessed replay/rebuild plan before cutover. The retained
`indexes.token-store` property does not create indexes; the selected backend owns
its schema/indexes. Relational token writes and Mongo projection writes are separate
transactions. Tests cover named override selection, coexistence with a generic
store and committed-position recovery through a newly constructed JPA store.

### JPA tokens and Liquibase — restricted JSON upgrade implemented

Fresh/empty token schemas receive non-null `MASK` through shared schema evolution.
Populated old stores must run a separate offline, opt-in upgrade first. It validates
all rows, computes masks from complete segment layouts and normalizes supported
JSON token class names without rewriting payloads or positions. JSON global,
gap-aware and store-configuration tokens, plus absent tokens, are supported.
Owners, unfamiliar JSON, XML/Java serialization, replay, merged and multi-source
tokens block the whole upgrade. No processor is silently skipped or reset.

See the [upgrade procedure and synthetic tests](axon-framework-5-token-upgrade.md).
The ordinary preflight remains read-only. This implementation does not establish
compatibility with an uninspected deployment or end-to-end processor recovery.

**Still open:** unsupported token conversion, custom serializer shapes, old Mongo
token cutover, production segment inventories and event-source compatibility.
Moving MASK out of the old baseline addresses its checksum edit; other historic
baseline variants (including earlier MariaDB casing/BLOB edits) require explicit
history/schema review. Do not blanket-clear checksums or delete token rows.

The retained H2 payload column is `VARBINARY`; strict Hibernate validation of
the native token entity expects `BLOB`. Native reads and schema-validation
compatibility are separate checks; the token upgrade does not change payload types.

Decision: ADR-034 supersedes ADR-024's placement of MASK directly in old baselines.

### Snapshots and first-event-only repository — known limitations

Datapool defaults to a converter-backed **in-memory** `SnapshotStore`. Snapshots
are lost on restart; durable snapshot storage and compatibility with existing
Framework 4 snapshots have not been established. Applications that need durable
snapshots must supply and verify an appropriate implementation. Historic event
replay must be made compatible independently of snapshot behavior.

The first-event-only repository retains its state-evolution semantics but reads
the full event source to preserve the concurrency boundary. Its former read
optimization is absent. It does not use snapshots and cannot be combined with
strict deletion. No replacement read-performance optimization is included.

Decision: ADR-016 (`specs/adr/016-native-datapool-repositories-and-snapshots.md` in the source repository).

### Dead-letter queue — no active replacement

No DLQ implementation is configured in this OSS migration. The unavailable
`DeadLetterEntry` entity scan was removed; existing Liquibase table definitions
and stored rows remain. A retained table does not mean dead-letter processing is
active. Applications needing enqueueing, inspection or replay must separately
select a supported implementation and assess existing-row compatibility.

Decision: ADR-022 (`specs/adr/022-native-jpa-view-handler-wiring.md` in the source repository).

## Verification still outstanding

Previously recorded focused checks passed, including 70 JPA service/repository integration tests,
40 Mongo projection integration tests, and nine provisioning tests across H2,
MariaDB, PostgreSQL and SQL Server. These were separate runs. On 2026-12-22 the final combined reactor also passed,
including all 82 JPA integration tests, all 40 Mongo integration tests and 11
provisioning tests across all five database dialects.

Oracle provisioning previously failed before schema provisioning with
`ORA-12514`. On 2026-12-22 both Oracle suites passed after configuring explicit
loopback listener registration in the disposable fixture and checking JDBC
readiness. The baseline and final combined reactor reruns also passed. This does not
establish historic-store upgrade readiness.

The requested full integration-test reactor is green. Existing-store
compatibility, deployment restart/cutover and required historic replay still need
their own verification;
a green build alone cannot establish them. The detailed run history is retained
in `.axon4to5-migration/progress-history-through-2026-12-18.md`; the current
implementation and verification summary is `.axon4to5-migration/progress.md`.
The baseline and final combined full integration-test reactors passed on
2026-12-22. Follow-up preflight/default-store/spike work also has focused checks.

## Existing-token preflight (2026-12-22)

The caller selected inspection first because deployed token formats are unknown.
Without production access, start with the
[synthetic Axon 4 token lab](axon-framework-5-token-preflight.md): it includes a
real old-version writer, a bundled export and runnable preflight commands.
`TokenStorePreflight.inspect(connection)` in `polyflow-liquibase` is an explicitly
invoked JDBC API; it is not registered at application startup. Run it against a
quiesced backup/copy with read-only credentials before designing the upgrade.

```kotlin
import io.holunda.polyflow.liquibase.migration.TokenStorePreflight

val inspection = TokenStorePreflight.inspect(connection)
// inspection.tablePresent, inspection.maskColumnPresent, inspection.entries
```

The caller owns the connection and transaction. The optional `schema` argument
selects a schema explicitly; otherwise the connection's current schema is used.
Some drivers require a transaction to read large objects. The API does not change
connection settings or close the connection, and it does not print payloads.

Each entry reports processor name, segment, nullable mask, declared token type,
whether an owner value is present, and a bounded prefix hint: `EMPTY`, `JSON_LIKE`,
`XML_LIKE` or `UNKNOWN`. Owner presence does not establish a live claim. JSON/XML
appearance does not validate syntax, resolve old class names or prove Framework 5
compatibility. Unreadable LOBs and unfamiliar encodings remain `UNKNOWN`.

Use the report to identify processors/segments and serialization prerequisites.
It performs no schema update, token conversion, claim, reset, checksum change or
migration. A stable inventory requires processors stopped or a consistent copy.
Do not use the report alone as an upgrade-readiness verdict.

## Historic-event feasibility result (2026-12-22)

The executable routing spike establishes that a converter-only replacement is
insufficient for renamed events: native handler selection rejects the old name
before conversion. Test-only pre-routing name normalization lets the historic
process-definition JSON shape reach the current handler with an empty payload.
The tested conversion invocation receives payload and target type, so the adapter
must explicitly retain original type/version information for transformation.

No production adapter is installed and the old upcasters remain disabled. The
spike uses an explicit revision marker, not stored null-revision mapping. Native
store reads, aggregate replay, all XML fixtures, Camunda variable maps and tag/
concurrency semantics still need proof. See ADR-031 in the source repository.

## Snapshots and DLQ follow-up assessment

Default JPA tokens do not provide persistent snapshots or a DLQ. No active DLQ
configuration was found in the repository. Neither capability is enabled by this
follow-up. Durable snapshots are a performance/restart requirement to specify
after compatible event replay is proven; they cannot substitute for historic-event
compatibility. A DLQ needs an explicit ordering/retry/replay design and existing-row
compatibility assessment before implementation. Existing limitations above remain.
