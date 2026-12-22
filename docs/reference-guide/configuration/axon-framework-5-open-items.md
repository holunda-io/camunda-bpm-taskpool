# Axon Framework 5: exclusions and open questions

Status updated on **2026-12-22**. This records the agreed migration boundary and the
remaining work; it does not establish production upgrade readiness. See the
[migration guide](axon-framework-5-migration.md) for implemented API changes.

## At a glance

| Item | Current limitation or decision |
| --- | --- |
| Historic events | Upcasters and their tests are disabled. Historic-event transformations and replay compatibility are not established. |
| Mongo tokens | Overridable JPA default is implemented and tested; old-token cutover remains open. |
| Existing JPA tokens | Fresh schema has MASK; upgrading existing rows, token serialization and Liquibase checksums remains open. |
| Snapshots | Default storage is in memory; durable storage and legacy snapshot compatibility are unverified. |
| DLQ | No active implementation or replay support is configured; existing tables are retained. |
| First-event-only repository | Reads the full source; old read optimization, snapshots and strict deletion are unsupported for this option. |
| Separate scope | Boot 4, licensed modules, DCB/workflow redesign and automatic data migration are deferred or excluded. No sagas exist to migrate. |
| Verification | Oracle provisioning and the final full reactor pass; production token cutover and historic replay remain unverified. |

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

**Unavailable behavior:** historic event-type renames, XStream XML repairs,
missing-field defaults and older payload/correlation transformations. Current
JSON event tests do not establish that historic XML or old JSON revisions can
be read or replayed.

**Open question:** how to restore those transformations while retaining OSS
5.4.3? The documented `EventTransformation` successor belongs to a separate
Axoniq module. A custom solution using an OSS conversion SPI has only been
identified as a possible design; none has been implemented or verified.

**Before using historic stores:** agree a compatibility design, restore every
transformation, and run historic XML/JSON fixtures and event-store replay tests.
Retain event identities, versions and Camunda variable-map semantics. Do not
assume that substituting Jackson XML for XStream preserves its wire format.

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

### JPA tokens and Liquibase — fresh installs fixed, existing upgrades unresolved

Fresh-install event-processing baselines now include the non-null `MASK` column
required by Framework 5. Both core and view deployment masters use the shared
changeset identity. Fresh provisioning and JPA schema validation have been tested.

**Not implemented:** an upgrade for already provisioned databases. Existing
baseline checksums change. Existing token rows need correct masks reconstructed
from each processor's complete segment set; setting every row to zero is not a
general solution. Serialized token class-name compatibility also needs assessment.

**Before upgrading an existing deployment:** design and test the schema upgrade,
mask population, serialized-token handling, Liquibase checksum handling, and
operational cutover. Do not treat clearing checksums, deleting tokens or a green
fresh-database test as that migration.

Decision: ADR-024 (`specs/adr/024-framework-5-token-mask-baseline.md` in the source repository).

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
