# Axon Framework 4 → 5 migration — consolidated progress

Updated: **2026-12-23**. The full integration reactor passed with the opt-in JSON
token upgrade in 4m32s. Focused Liquibase unit tests and Detekt also passed.
Deployment cutover and historic-event compatibility remain separate work.

## Resume here

The main code/API adaptations listed below are implemented and have focused
verification. The complete migration is **not established as production ready**:
historic-event compatibility, unsupported token formats and deployment-specific
cutover remain open. The latest full integration reactor includes the token
upgrade. Do not resume from the original pending recipe queue.

1. Rehearse the opt-in JSON token upgrade using the synthetic Axon 4 lab. Validate
   real deployment formats, checksum histories and event-source compatibility before rollout.
2. Legacy storage mappings and the process-definition JSON read boundary are
   implemented (ADR-036/037). Next prove managed domain aggregate replay for this
   path, then restore XML and the other historic transformations with fixture parity.
3. Specify snapshot and DLQ requirements; neither is enabled by default in this follow-up.

User-facing decisions and open questions:
[exclusions and open items](../docs/reference-guide/configuration/axon-framework-5-open-items.md).
Detailed historical evidence, commands and temporary log paths:
[archived progress](progress-history-through-2026-12-18.md).
Temporary `/tmp` logs may no longer be present; recorded passes are not a fresh
verification of subsequent commits.

## Selection arguments (retained)

```text
framework=axon configuration=spring mode=project execution=inline
skip-openrewrite=true max-subagents=0 auto=false
```

OpenRewrite was reported complete by the caller and was not rerun. Keep OSS Axon
Framework 5.4.3, Spring configuration and aggregate/projection architecture.
Parent POM selects Spring Boot 3.5.16. There are no application sagas.

## Implemented code and configuration

| Area | Consolidated state |
| --- | --- |
| Event identities | Native event versions/tags retain existing identifiers and payload contracts; historic stored-event readability is not yet verified. |
| Datapool | Native entity/repository registration, snapshot policy and converter-backed in-memory snapshots. First-event-only semantics retained with full-source reads; strict deletion combination rejected. |
| Taskpool | Native managed repository access, external handlers and processing-context filtering. |
| Command senders | Native messages, result futures, callbacks and sequential dispatch in Datapool and Taskpool senders. |
| Queries | Removed incompatible gateway extension; native revision helpers, subscription-based waits and optional results. |
| Simple view | Explicit native processor and ordered replay lifecycle with an in-memory token store. |
| JPA view | Native timestamp/entity wiring, contextual handler query emitters, explicit runtime test starter and updated test contracts. |
| Mongo view | Native processor/replay wiring and original identity. JPA-backed `mongoViewTokenStore` defaults under Boot, with a named override. Mongo projections retained. |
| Test configuration | Removed unused legacy serializer/metrics/saga beans; isolated test token stores; updated engine-support gateway mocks. |
| Liquibase | Shared MASK schema evolution and separate opt-in JSON token upgrade. XML/Java/composite/custom tokens and deployment-specific cutover remain open. |

## Recorded verification

Focused counts come from separate runs; do not sum overlapping suites. The full
integration reactor outcome is recorded separately below.

| Area | Latest recorded focused outcome |
| --- | --- |
| Datapool / Taskpool core | 20 / 60 tests passed. |
| Datapool / Taskpool sender | 12 / 29 tests passed. |
| View API / client / simple view | 52 / 9 / 51 tests passed. |
| JPA view | 27 unit tests and all 82 integration tests passed, including three revision-support cases and 25 task repository cases. |
| Mongo view | 24 unit tests and 40 projection/repository integration tests passed after the JPA default and asynchronous capture fix. Store-instance position recovery is covered; existing-token cutover remains unproven. |
| Liquibase | 29 unit tests and 26 integration tests passed across H2, MariaDB, PostgreSQL, SQL Server and Oracle, including the opt-in JSON token upgrade and native token reads. Strict schema-validation limits are documented separately. |
| Engine-client | Six tests passed together, including both property-test contexts. |
| Collector / engine support | 17 collector unit tests and two real Spring/Camunda smoke tests passed. |
| Detekt | Changed-module checks recorded in the archive; starter module needed direct test-source CLI checking because its standard target had no main Kotlin directory. |
| Full integration reactor | Passed on 2026-12-23 with the JSON token upgrade, in 4m32s. Includes 82 JPA and 40 Mongo integration tests. Historic-store readiness remains unproven. |

## Deferred or unsupported

- The old upcaster chain/tests remain commented out. An opt-in process-definition
  registration JSON read path is restored; XML and other families remain unavailable.
- Mongo has an overridable JPA default; old Mongo token documents are not automatically read or migrated.
- Read-only preflight and a restricted JSON token upgrade are implemented. Unsupported formats/types, deployment checksum variants and end-to-end cutover remain open.
- Durable snapshot storage and Framework 4 snapshot compatibility have not been established; the default is in memory.
- No active replacement DLQ; preserved tables do not provide queue processing or replay.
- First-event-only repository no longer provides its old read optimization and does not support strict deletion or snapshots.
- Boot 4, licensed Axoniq modules, DCB/workflow redesign and automatic stored-data migration are outside the agreed implementation scope.

Decisions are documented in ADR-011 through ADR-037. The open-items page is the
consolidated deployment-facing inventory; this file records implementation and
verification status. The historical archive preserves decisions and earlier
failures without treating them as current blockers.

## Follow-up authorized (2026-12-22)

- Caller approved the proposed order: Oracle/full-reactor baseline, existing JPA
  token upgrade, default durable tokens for Mongo, historic-event compatibility
  spike, then assess snapshot/DLQ work against requirements.
- Revised Mongo decision: Polyflow should supply a default JPA-backed
  mongoViewTokenStore, overridable by an application-supplied compatible store
  (including a licensed Mongo implementation). ADR-027 supersedes ADR-023's
  mandatory application-supplied store requirement; implementation is complete.
- No production database changes or automatic token resets are authorized by
  running the verification suites; upgrade tooling will be tested in disposable databases.

## Oracle baseline follow-up (2026-12-22)

- Reproduced ORA-12514; explicit database naming and a two-minute JDBC wait alone did not fix it. Container diagnostics showed services in v$services but none advertised by lsnrctl.
- In the disposable Oracle XE fixture, set LOCAL_LISTENER in memory to TCP 127.0.0.1:1521 and request registration, then wait for a real connection. Both Oracle core/view provisioning tests passed. ADR-028 and migration guide document the fixture-only change.
- Final module Detekt passed. Full requested reactor is now running; no full success is claimed yet. Logs: /tmp/polyflow-oracle-local-listener-dec22.log and /tmp/polyflow-full-reactor-dec22.log.

## Follow-up verification complete (2026-12-22)

- Oracle fixture sets loopback LOCAL_LISTENER in memory, requests registration and
  waits for JDBC readiness. Final reactor verifies both Oracle schemas.
- JPA service fixtures isolate tokens per in-memory event stream; all 82 integration
  tests pass. Mongo test capture no longer clears invocations during async emission
  and awaits expected payloads; all 40 Mongo integration cases pass.
- Read-only TokenStorePreflight API inspects native schema, identities, nullable masks,
  declared types, owner-value presence and bounded payload hints. Two focused tests
  and all 11 five-dialect provisioning cases pass. No automatic migration or startup
  inspection is registered. Caller chose preflight because deployed formats are unknown.
- Mongo now defaults to a JPA-backed named mongoViewTokenStore through Boot auto-config.
  Optional JPA API does not impose a relational backend on custom-store applications.
  The default is not an unqualified default candidate and does not suppress the generic
  store. Focused tests cover custom overrides, missing infrastructure, inactivity
  without the Mongo view, generic coexistence and committed position recovery across
  store instances. Existing token-position cutover is not implemented.
- Historic JSON routing spike passes alongside the other three active Taskpool event
  tests. Converter-only replacement cannot handle old qualified names before routing;
  the tested path receives payload rather than the complete original event header.
  Test-only normalization routes one old JSON shape. No production adapter or XML/
  aggregate replay compatibility is claimed; original upcasters remain disabled.
- Final ./mvnw integration-test failsafe:verify -Pitest -T4 -Dstyle.color=always passed
  all reactor modules in 5m23s. Log: /tmp/polyflow-followup-final-reactor-dec22.log.
- Module Detekt checks passed for Liquibase, JPA, Mongo and Taskpool events. ADR-027
  through ADR-032 and reference docs describe the changes. No commit was created.
- Snapshots and DLQ were assessed separately: default JPA tokens do not provide either.
  Persistent snapshots need replay compatibility and restart/performance requirements;
  a DLQ needs ordering/retry/replay semantics. Neither is enabled by this follow-up.

- Final Mongo unit run passed all 24 cases, including named custom overrides with
  JPA APIs both present and filtered out. Packaged auto-configuration import entry
  was verified in the module JAR. Log: /tmp/polyflow-mongo-default-jpa-all-tests-dec22.log.

## Synthetic old-version token lab (2026-12-22)

- Caller has no production data and requested generation using an old version.
  Added a standalone, non-reactor Axon 4.13.2 JpaTokenStore writer under the
  Liquibase test fixtures. Its old dependencies do not enter the Framework 5 reader.
- Generated an old-schema H2 database and SQL export with 36 rows: JSON/XML/Java
  serialization, global/gap-aware/replay/multi-source/absent/owned tokens and
  1/3/4 segment layouts. Fixed token clocks; only synthetic values. No MASK column.
- Checked in the export and added a normal regression using a SELECT-only H2 user.
  An optional file path reads the original generated database with IFEXISTS and
  ACCESS_MODE_DATA=r. The reader asserts the old store class is absent and writes
  a payload-free target/axon4-token-preflight.txt report.
- Isolated old generator execution passed. Bundled-export inspection passed and
  direct original-file inspection passed; SHA-256 verified the database file was
  unchanged. Counts: 11 JSON_LIKE, 11 XML_LIKE, 11 UNKNOWN (Java) and 3 EMPTY.
- All 7 Liquibase unit tests passed. Module Detekt passed. ADR-033 and the navigable
  token preflight lab guide document regeneration and both reader modes. No commit.
- These fixtures unblock implementation/testing of known migration cases. They do
  not prove actual deployment compatibility or generate domain-event histories or
  Mongo token collections. No stored token conversion or processor reset was added.

## Opt-in JSON token upgrade (2026-12-22)

- Caller approved continuing from the synthetic-data lab. Separate authorized
  stored-token work; the code-migration skill itself excludes stored-data changes.
- Added `TokenStoreUpgrade.plan` and a standalone, offline Liquibase changelog.
  Supports strictly validated JSON global/gap/config tokens and absent tokens.
  Preserves payloads, timestamps, positions and identities; computes complete
  segment masks and canonicalizes type metadata. Explicit stopped-processors
  acknowledgement required; owner values and unsupported tokens block all changes.
- Removed only the MASK edits from old event baselines and added shared schema
  evolution. Ordinary startup blocks populated no-MASK stores and nullable MASK.
  Earlier MariaDB casing/BLOB edits and intermediate baseline histories still need
  deployment review; no checksum/history clearing is provided.
- H2 baseline payload VARBINARY differs from native BLOB under strict Hibernate
  validation. Native read tests use no schema management; this separate mismatch
  is documented, not hidden by changing production schema or application settings.
- User procedure: `docs/reference-guide/configuration/axon-framework-5-token-upgrade.md`.
  ADR-034 records scope, transaction/retry limits and release requirements.
- Verification: all 25 Liquibase unit tests, all 16 integration tests across five
  databases, and module Detekt passed on 2026-12-22. The full integration reactor
  was interrupted before execution. On 2026-12-23, a server restart interrupted
  monitoring and stopped the next attempt before a final result. A complete rerun
  passed: `./mvnw integration-test failsafe:verify -Pitest -T4 -Dstyle.color=always`,
  4m32s, including 82 JPA and 40 Mongo integration tests. Log:
  `/tmp/polyflow-token-upgrade-reactor-recovery.log`.
  No production database was accessed or changed; no commit requested.

## Historic storage boundary (2026-12-23)

- Resumed historic-event work after the JSON token upgrade reactor passed.
- Added LegacyEventStoreBoundaryTest in the Liquibase module: actual H2 legacy
  baseline plus a synthetic stored row, real Hibernate and unmodified native JPA
  engine. Sourcing fails on the different native table before conversion. Stored
  row identity, null revision and sequence remain unchanged.
- Separate contract regression proves EventTypeResolver.DEFAULT maps null/empty
  versions to 0.0.0 and preserves explicit versions. This corrects the earlier
  test-only assumption without claiming a successful historic database read.
- ADR-035 records the prerequisite: establish compatible legacy storage mapping
  or adapter and verify sourcing/streaming/concurrency before production upcasting.
  No production adapter, historic rewrite or upcaster restoration is included.
- Both focused tests, all 27 module unit tests and module Detekt passed.
  This is test/documentation work plus a test-scoped Mockito-Kotlin dependency;
  no production adapter is installed. The prior full reactor predates these
  two new unit tests, which are covered by the focused unit suite.

## Opt-in legacy aggregate event mapping (2026-12-23)

- Caller approved implementing the compatible storage boundary after ADR-035.
- Added five explicit JPA mapping resources under META-INF/polyflow, not an
  automatically discovered META-INF/orm.xml. They map AggregateEventEntry onto
  the retained DOMAIN_EVENT_ENTRY columns with nullable revisions. MariaDB keeps
  identity generation; other baselines use DOMAIN_EVENT_ENTRY_SEQ allocation 50.
- H2 uses binary columns, other baselines retain LOB semantics including PG OIDs.
  No baseline/schema/history changes, event rewrites or generator resets.
- Native H2 sourcing, streaming, append and stale-append checks passed within the
  28-test unit suite. The final strengthened contract consumes the full source
  consistency marker and rechecks original stored bytes. All 21 integration tests
  passed across H2, MariaDB, PostgreSQL, SQL Server and Oracle. Final 28 unit tests
  and module Detekt passed. Native streams use the engine's firstToken() contract.
- ADR-036 and the navigable legacy-event-store guide document explicit selection,
  native engine version coupling, schema/generator prerequisites and limitations.
  No historic payload adapter, restored upcaster or domain aggregate replay yet.

- Verified all five mapping resources in the built module JAR. Local documentation
  links and git diff whitespace checks pass. Logs: /tmp/polyflow-event-mapping-itests.log,
  /tmp/polyflow-event-mapping-unit-final.log and /tmp/polyflow-event-mapping-detekt.log.
- The earlier full reactor result predates these optional mapping resources;
  the current change has focused unit and five-database integration verification.
  Resources are not automatically activated. No deployment database was accessed;
  all new databases/data were disposable synthetic tests. Changes uncommitted.

## Process-definition JSON read compatibility (2026-12-23)

- Caller approved continuing with historic transformations. Added the explicit
  ProcessDefinitionCompatibilityStorageEngine in polyflow-taskpool-event, with
  compile-scoped Jackson core/databind/annotations. No automatic Spring bean.
- It recognizes old-name native revision 0.0.0 and current-name 0.0.0/1, decodes
  JSON using a copied application mapper and emits the current revision-two event.
  Missing payload uses the domain VariableMap default; supplied maps retain values.
  Original read MessageType is retained under a stream context ResourceKey.
- Identifiers, timestamps and nullable metadata are retained. Native source and
  tracking contexts are carried by Entry.map; read criteria expand aliases before
  the native engine filters rows. Source strategy, position and writes are unchanged.
- Unknown registration revisions, malformed/ambiguous historic JSON, unsupported
  legacy formats and oversized historic payloads fail explicitly. Current revision
  two and unrelated families pass through. The native sentinel does not reveal
  whether the original database revision was null, empty or explicitly 0.0.0.
- Native mapped-store tests exercise a real null-revision row, current-name filtered
  source/stream, typed annotated-handler routing, provenance, consistency marker,
  append/stale append, tracking resume and unchanged stored payload/metadata bytes.
  All 26 Liquibase integration tests passed across five backends. Both modules'
  Detekt checks passed. Final unit run: event module 15 passed; Liquibase 29 passed.
- ADR-037 and the navigable process-definition compatibility guide cover activation
  and mapper requirements. XML, other event families and managed domain aggregate
  replay remain open. No old upcaster chain/test is re-enabled or counted as passing.
- The earlier full reactor predates this adapter; current checks are the focused
  dependency-reactor unit run and five-backend integration run. No deployment
  database was accessed or changed; edits remain uncommitted.

- Final logs: /tmp/polyflow-process-definition-unit-final.log,
  /tmp/polyflow-process-definition-itests.log and /tmp/polyflow-process-definition-detekt.log.
  Local documentation links resolve and git diff --check passes.
