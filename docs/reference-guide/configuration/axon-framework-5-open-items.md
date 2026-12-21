# Axon Framework 5: exclusions and open questions

Status consolidated on **2026-12-21** from work recorded through 2026-12-18. This records the agreed migration boundary and the
remaining work; it does not establish production upgrade readiness. See the
[migration guide](axon-framework-5-migration.md) for implemented API changes.

## At a glance

| Item | Current limitation or decision |
| --- | --- |
| Historic events | Upcasters and their tests are disabled. Historic-event transformations and replay compatibility are not established. |
| Mongo tokens | Application must supply durable `mongoViewTokenStore`; backend choice and old-token cutover remain open. |
| Existing JPA tokens | Fresh schema has MASK; upgrading existing rows, token serialization and Liquibase checksums remains open. |
| Snapshots | Default storage is in memory; durable storage and legacy snapshot compatibility are unverified. |
| DLQ | No active implementation or replay support is configured; existing tables are retained. |
| First-event-only repository | Reads the full source; old read optimization, snapshots and strict deletion are unsupported for this option. |
| Separate scope | Boot 4, licensed modules, DCB/workflow redesign and automatic data migration are deferred or excluded. No sagas exist to migrate. |
| Verification | Oracle provisioning and a green complete reactor run remain outstanding. |

## Agreed scope exclusions

| Topic | Decision for this migration |
| --- | --- |
| Distribution | Keep open-source Axon Framework 5.4.3. Do not add licensed Axoniq modules to resolve missing APIs. |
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

### Mongo TokenStore — application contract resolved, cutover unresolved

**Agreed:** retain Mongo projections and OSS Framework 5.4.3. Require an
application-provided durable `TokenStore` named **`mongoViewTokenStore`**. There
is no compatible built-in Mongo token-store replacement in the selected OSS
release. No automatic SQL or in-memory fallback was introduced. The known
`InMemoryTokenStore` implementation is rejected; applications must verify the
durability of their own custom or decorated stores.

**Still open for each consuming application:** select and configure the durable
implementation, manage its indexes, and decide how existing processor positions
will be preserved. The processor name remains
`io.holunda.camunda.taskpool.view.mongo.service`, but keeping that name does not
transfer tokens between backends.

Old `tracking-tokens` documents remain untouched and are not automatically read
by the new store. The retained `indexes.token-store` property no longer creates
indexes. No token-copy implementation or approved replay/rebuild cutover plan
is included. Establish compatible token positions or an explicitly assessed
replay plan before enabling the processor. Projection integration tests using
mock token infrastructure do not prove durable restart or legacy-token recovery.

Decision: ADR-023 (`specs/adr/023-native-mongo-view-token-store-boundary.md` in the source repository).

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
MariaDB, PostgreSQL and SQL Server. These are separate runs, not evidence of a
successful complete reactor run after all migration changes.

Oracle provisioning previously failed before schema provisioning with
`ORA-12514` (service `xepdb1` not registered). That remains unresolved; subsequent
baseline changes have not been verified on Oracle.

Before declaring the migration ready, rerun the complete build and integration
suite after fixing remaining failures. Existing-store compatibility, durable
token restart/cutover and any required historic replay need their own verification;
a green build alone cannot establish them. The detailed run history is retained
in `.axon4to5-migration/progress-history-through-2026-12-18.md`; the current
implementation and verification summary is `.axon4to5-migration/progress.md`.
No build was rerun for the 2026-12-21 documentation consolidation.
