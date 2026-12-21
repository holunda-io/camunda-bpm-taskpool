> Historical migration log through 2026-12-18. Resume instructions, queue states,
> commit status and failures below describe their original point in time.
> See [current progress](progress.md) for the consolidated status.

# Axon Framework 4 → 5 Migration — Progress

## ▶︎ RESUME HERE

- next: Continue the remaining Framework 5 aggregate/repository and JPA configuration migration; restore historic-event compatibility before deployment. Native query support is verified and the parent currently selects Boot 3.5.16.
- recipe-loop: aggregate (1/8)
- recipe: aggregate
- source: io.holunda.polyflow.datapool.core.business.DataEntryAggregate
- verify: ./mvnw -B -DskipTests compile
- tree: existing migration checkpoint committed as 51d46b97a; temporary upcaster disablement recorded in the next commit
- awaiting-caller: no; user authorized checkpoint and temporary upcaster disablement

## Selection arguments (frozen frame)

```
framework=axon configuration=spring mode=project execution=inline
skip-openrewrite=true max-subagents=0 auto=false
```

## OpenRewrite

status: success (reported by caller; not rerun)
ts: before this invocation
note: Continue existing rewrite output. Retain open-source Axon Framework 5.4.3, aggregate architecture, and Spring wiring. No application sagas.

## Recipe status

| # | Recipe | Status | Items done/total | Last commit |
|---|--------|--------|------------------|-------------|
| 1 | aggregate | partially-blocked | 0/4 | — |
| 2 | event-processor | pending | 0/? | — |
| 3 | command-gateway | pending | 0/? | — |
| 4 | query-gateway | pending | 0/? | — |
| 5 | query-handler | pending | 0/? | — |
| 6 | interceptors | pending | 0/? | — |
| 7 | saga | skipped | 0/0 | — |
| 8 | event-store | pending | 0/? | — |

## Queue

| # | recipe | source | status | last-commit | notes |
|---|--------|--------|--------|-------------|-------|
| 1 | aggregate | `core/datapool/datapool-core/src/main/kotlin/io/holunda/polyflow/datapool/core/business/DataEntryAggregate.kt` | blocked | — | prerequisite-not-compiling: remaining Kotlin annotations/repository APIs; upcasters temporarily disabled |
| 2 | aggregate | `core/taskpool/taskpool-core/src/main/kotlin/io/holunda/polyflow/taskpool/core/process/ProcessDefinitionAggregate.kt` | pending | — | Not processed; prerequisite assessment precedes recipe execution |
| 3 | aggregate | `core/taskpool/taskpool-core/src/main/kotlin/io/holunda/polyflow/taskpool/core/process/ProcessInstanceAggregate.kt` | pending | — | Not processed; prerequisite assessment precedes recipe execution |
| 4 | aggregate | `core/taskpool/taskpool-core/src/main/kotlin/io/holunda/polyflow/taskpool/core/task/TaskAggregate.kt` | pending | — | Not processed; prerequisite assessment precedes recipe execution |

## Caller decisions log

- 2026-12-15 — User: OpenRewrite already ran; framework migration only; no sagas.
- 2026-12-15 — User: "Keep open-source Axon Framework; assess the upcaster compatibility blocker."

## Verified prerequisite changes

- Corrected composite Datapool event tags and process-variable instance tags.
- Retained event revisions using `@Event(version=...)`; retained lifecycle command versions and routing via `@Command`.
- Added direct event-sourcing dependencies to both event modules.
- Added ADR-011 and published migration/compatibility assessment in the reference guide.
- Datapool events: 6 tests passed (3 new regression tests, 3 existing mapper tests).
- Taskpool API: 5 tests passed (1 new version/routing test, 4 existing sorter tests).
- Taskpool event slice: 2 new tests passed, including revision checks for all 22 concrete event types.
- Detekt: green for core/datapool/datapool-event, core/taskpool/taskpool-api, core/taskpool/taskpool-event.
- Isolated-test Kotlin profile and temporary source-root overrides removed after green verification. Copied inputs remain only in ignored target output.

## Verification commands

```
./mvnw -B -f core/datapool/datapool-event/pom.xml test -Dtest=DataEntryEventTagTest,MappersTest
./mvnw -B -f core/taskpool/taskpool-api/pom.xml test -Dtest=ProcessInstanceCommandVersionTest,CommandSorterTest
./mvnw -B -f core/taskpool/taskpool-event/pom.xml -P isolated-ProcessVariablesChangedEvent test -Dtest=ProcessVariablesEventTagTest
./mvnw -B -P detekt -pl core/datapool/datapool-event,core/taskpool/taskpool-event,core/taskpool/taskpool-api antrun:run@detekt
./mvnw -B -DskipTests compile
```

The isolated profile was removed after passing; re-create it through the isolated-test helper to rerun that command. It compiled the four event API source files and one test file using temporary copied Kotlin source roots. The two other test commands require locally installed reactor prerequisites, because the parent's fixed failIfNoTests setting rejects focused test selectors in prerequisite modules.

## Initial compile status (before temporary disablement)

Normal compile fails in `core/taskpool/taskpool-event` with 114 unique source diagnostics, primarily unresolved upcaster APIs and cascading inference errors. Later reactor modules are not verified. Log: `/tmp/polyflow-af5-normal-compile.log`.
This is a paused migration, not an exhausted recipe queue or a deployable result.

## Recipe result

**Result:** 🚧 Blocker
**Source:** `io.holunda.polyflow.datapool.core.business.DataEntryAggregate`
**Recipe:** axon4to5-aggregate

**Notes:** `prerequisite-not-compiling`. The event dependency module cannot compile against the selected Framework 5.4.3 because the rewritten upcaster imports name removed APIs. Source changes above are verified message prerequisites, not a successful aggregate migration. Historic XML and JSON transformations remain in place. Custom repositories, snapshots, gateways and processors still need migration after compatibility is resolved.

**Learnings:** See the dated `blocker`, `investigation`, `project-shape` and `compile-error` entries in learnings.md, including the selected distribution and the project's required XML repairs and type rename.

**Options:**
- [ ] **skip** — retain the current partial state and continue independent recipes when their prerequisites allow it.
- [ ] **revert** — undo only this recipe's changes; retain caller's original OpenRewrite output.
- [ ] **solve-manually** — resolve the open-source compatibility prerequisite, then re-enter the aggregate recipe.

Caller chose to assess the blocker and keep open source; no data migration or commercial dependency was introduced.

## Existing migration checkpoint requested by caller

User authorized committing the current incomplete migration, including their Spring Boot 4.2.0 upgrade, and temporarily commenting out legacy upcasters afterward.

Before checkpointing, attempted the required Maven Detekt goal for all 19 modules with changed Kotlin files. Results:

- `core_bus-jackson`: passed.
- `core_datapool_datapool-api`: passed.
- `core_datapool_datapool-core`: blocked.
- `core_taskpool_taskpool-api`: passed.
- `core_taskpool_taskpool-core`: blocked.
- `core_taskpool_taskpool-event`: passed.
- `integration_camunda-bpm_engine-client`: blocked.
- `integration_camunda-bpm_springboot-autoconfigure`: blocked.
- `integration_camunda-bpm_springboot-starter`: blocked.
- `integration_camunda-bpm_taskpool-collector`: blocked.
- `integration_camunda-bpm_taskpool-job-sender`: blocked.
- `integration_common_datapool-sender`: blocked.
- `integration_common_tasklist-url-resolver`: passed.
- `integration_common_taskpool-sender`: blocked.
- `view_jpa`: blocked.
- `view_mongo`: blocked.
- `view_simple`: passed.
- `view_view-api-client`: passed.
- `view_view-api`: passed.

Blocked checks fail before Detekt due to missing reactor snapshot dependencies or missing Testcontainers dependency versions. The current root reactor cannot load the Liquibase, JPA-view and Mongo-view POMs. This checkpoint does not claim successful compilation or tests for all migration changes.

## Current state after temporary upcaster disablement

- Caller authorized committing the existing migration and commenting out upcasters for now; confirmed that the Spring Boot 4.2.0 version change was intentional.
- Existing migration checkpoint: `51d46b97a` (130 files including progress/learnings).
- Commented Taskpool/Datapool upcaster implementations, factories, helpers and dependent tests in place; commented Datapool import and Spring registration. No Maven source/test exclusions or no-op replacements.
- Verified all 15 commented files preserve the original source/assertion lines from the checkpoint exactly, ignoring their new line-comment prefixes.
- `./mvnw -B -f core/taskpool/taskpool-event/pom.xml clean test`: green, **3 tests run**, 0 failures/errors/skips. This is now a full module run, without isolated profiles; upcaster tests are commented and not counted.
- `./mvnw -B -f core/taskpool/taskpool-event/pom.xml -P detekt antrun:run@detekt`: green.
- `./mvnw -B -f core/datapool/datapool-core/pom.xml -P detekt antrun:run@detekt`: blocked before Detekt by missing local `polyflow-liquibase:4.7.1-SNAPSHOT`.
- `./mvnw -B -f core/datapool/datapool-core/pom.xml compile -Dmaven.test.skip=true`: fails in Kotlin kapt on existing Java-class-valued entity annotation expressions (`Unsupported compile-time value CALL ... <get-java>`).
- Root reactor still cannot load the Liquibase/JPA-view/Mongo-view POMs: Spring Boot 4.2.0 manages Testcontainers 2.0.5 with renamed artifacts, while those POMs use old artifact IDs.
- ADR-012 records the temporary exception to ADR-011. Historic XML/JSON replay is not supported by this checkpoint. No stored events or tracking tokens were changed.

The initial recipe result above is historical. The missing upcaster API compile failure is bypassed with caller authorization; aggregate/configuration migration and historic-event compatibility are unfinished.

## Native query support and gateway-extension removal

- Caller authorized removing axon-gateway-extension rather than waiting for its Framework 5 port.
- Removed the dependency and version property. All Kotlin/POM references to its classes have been migrated; filtered dependency trees for the View API, query client and simple view contain no io.holixon.axon.gateway artifacts.
- Added native RevisionValue, RevisionQueryParameters and QueryResponseMessages in io.holunda.polyflow.view.query. Metadata retains projectionRevision/queryTimeout keys and uses string values; timeout units remain seconds.
- DataEntryQueryClient uses native subscription queries for revision waits, with a configurable 30-second default, error/timeout propagation and cancellation. Ordinary queries remain direct typed queries. Task clients retain Optional results.
- Updated simple-view processor wiring, token-store scope and asynchronous replay lifecycle. Removed duplicate registration of deprecated nullable task handlers while retaining the direct-call methods.
- Full module tests: View API 52 passed; query client 9 passed; simple view 51 passed. Includes real query-bus revision/update and empty-task tests.
- Detekt green for view/view-api, view/view-api-client and view/simple.
- Migrated JPA helper imports, update payload types and revision-aware test clients. Full JPA compile still fails at the existing DeadLetterEntry EntityScan. Three focused JPA update-helper tests pass in /tmp/polyflow-jpa-query-update-check against byte-identical source/test copies. This isolated check does not claim that the full JPA module compiles or its integration tests pass.
- ADR-015 and reference-guide/client documentation cover the import and metadata changes. No stored events, tracking tokens or upcaster restoration were included.
- These fixes, along with the prior class-literal and engine-client test fixes, remain uncommitted for caller review.

## Native Datapool repositories and snapshots

- Replaced removed Framework 4 snapshot triggers, repository builders, parameter resolver package and aggregate lifecycle calls in Datapool Core.
- Spring now supplies an explicit EventSourcedEntityModule. Its lifecycle registers the same native repository with StateManager and entity command handling. DataEntryAggregate retains the DataEntryAggregate tag through @EventSourcedEntity; no duplicate Spring aggregate registration.
- Standard repository uses SnapshotPolicy.afterEvents(snapshotThreshold) and a conditional converter-backed InMemorySnapshotStore. Snapshot copies retain identity/deletion state. Open-source 5.4.3 snapshots are transient; events/tokens/storage rows are untouched.
- Ported first-event-only sourcing to native EntityLifecycleHandler. Complete source consumption preserves concurrency boundaries but loses the previous read-performance shortcut. No snapshots; strict deletion with this mode is rejected explicitly.
- Upserts load or initialize within ProcessingContext and append exactly one event. Direct create commands return the data identity. Strict deleted-entry commands use EntityNotFoundException. Existing strict/lax, event payload and Jackson round-trip assertions remain covered.
- Aligned shared jackson-annotations to 2.22: Boot 3.5.16 otherwise selects 2.21, which lacks JsonApplyView required by Axon's Jackson 3.2.3 converter. Boot remains 3.5.16. Added the provided Jackson Kotlin module to the Datapool Spring test classpath.
- Final Maven test run: 20 tests passed, zero failures/errors/skips, including the actual Spring first-event-only integration test. Log: /tmp/polyflow-datapool-native-all-tests.log.
- Final Datapool Detekt passed: /tmp/polyflow-datapool-native-detekt.log.
- Shared-annotations regression reactor passed: bus-jackson 26 reported tests (2 existing skips), view-api 52, view-api-client 9, simple-view 51. Log: /tmp/polyflow-jackson-annotations-regression.log.
- ADR-016 and aggregate tuning documentation record APIs, properties and limitations. These fixes remain uncommitted. Taskpool/JPA migration blockers and historic-event upcaster compatibility are not resolved by these checks; no full-reactor success is claimed.

## Native Taskpool repository access (2026-12-16)

- Removed the obsolete manual EventSourcingRepository builder beans from TaskPoolCoreConfiguration. Existing Spring @EventSourced discovery supplies the three repositories; aggregate tags and String identifier types are retained.
- Migrated ExternalCommandHandler, ProcessDefinitionRegisterCommandHandler and ProcessInstanceVariablesChangeHandler to StateManager repository lookup, ProcessingContext, EventAppender and completion futures. Missing managed state is initialized for repeated task creation, definition registration and variable-first updates. Definition lifecycle operations require existing state and report EntityNotFoundException otherwise.
- Added @EntityCreator sourcing constructors. Replaced the process-instance creation command constructor with a static handler that appends the same started event and returns the instance identifier.
- Ported loadOptional to asynchronous Repository<String,T> access with an explicit ProcessingContext. The event-store importer filter uses UnitOfWorkFactory and preserves missing/existing/non-create decisions; storage failures propagate.
- Removed obsolete XStream/Serializer integration-test setup. Test event storage and token storage are exposed through native interfaces. Added the provided Jackson Kotlin module to the test classpath and Mockito-Kotlin for the storage-failure test.
- Ported event subscriptions and gateway calls in integration tests. Retained the enriched-task restored-state assertions through an explicit native managed-state read. Subscription registrations are cancelled after tests.
- Final Maven run: ./mvnw -o -pl core/taskpool/taskpool-core '-Dtest=*Test,*ITest' test: 60 passed, zero failures/errors/skips, including 7 Spring integration tests. Log: /tmp/polyflow-taskpool-native-all-tests.log.
- ./mvnw -o -P detekt -pl core/taskpool/taskpool-core antrun:run@detekt passed. Log: /tmp/polyflow-taskpool-native-detekt.log. git diff --check passed.
- ADR-017 and the existing Taskpool Core reference page document wiring and extension API changes. These fixes remain uncommitted with the prior migration fixes. No full-reactor success is claimed; remaining JPA/storage/upcaster compatibility work is unchanged.

## Native Datapool sender messages and callbacks (2026-12-16)

- Replaced removed asCommandMessage/withMetaData calls with annotation-resolved GenericCommandMessage construction. Change/delete/anonymize payloads and non-null string metadata are preserved. Removed unused generic sender method parameters and migrated identifier/type accessors.
- Migrated AxonCommandListGateway to sequential future composition. Successful callbacks retain native response identity, metadata and payload through a non-generic CommandResultMessage. Error callbacks receive Throwable. Later commands continue after failed command results; an immediate first-dispatch exception remains visible to the caller. Global and per-entry disabled modes still do not dispatch.
- Retained before-/after-commit transaction phases and completion cleanup. Tests verify both phases, rollback cleanup and reuse of a thread for the next transaction.
- Updated both public success/error callback interface pairs and logging handlers. Corrected the documentation examples to use the gateway handler interfaces actually consumed by Spring configuration; recorded the new Throwable error signature and non-generic success result signature.
- Narrowed PropertiesTestApplication to explicit property-binding configuration instead of scanning sender components that require an unrelated CommandGateway. Existing configuration-runner tests still exercise simple/transactional sender selection.
- Final Maven test run: ./mvnw -o -pl integration/common/datapool-sender '-Dtest=*Test,*ITest' test: 12 passed, zero failures/errors/skips. Log: /tmp/polyflow-datapool-sender-native-all-tests.log.
- Final module Detekt passed: /tmp/polyflow-datapool-sender-native-detekt.log. git diff --check passed.
- ADR-018 and the Datapool Sender reference page document the API changes. These fixes remain uncommitted with prior migration work. No full-reactor success is claimed; stored events, tokens, disabled upcasters and sagas are untouched.

## Native Taskpool sender callbacks (2026-12-16)

- Migrated Taskpool Sender's AxonCommandListGateway to the same native future-composition contract verified for Datapool Sender. Command lists retain order, callbacks run before the next dispatch, failed command results permit subsequent commands, and immediate first-dispatch errors remain visible to callers.
- Success callbacks now use non-generic CommandResultMessage, preserving response identity/payload/metadata. Error callbacks and LoggingTaskCommandErrorHandler accept Throwable. The existing sender enable flag and SENDER-001/002/003 codes remain intact.
- Replaced obsolete callback/generic-result tests with native controlled result futures while retaining create/assign sequencing coverage and disabled-send assertions. Added continuation-after-failure, immediate-dispatch-error, empty-list and response metadata checks.
- Added transaction tests covering both task commit phases, cleanup on thread reuse and rollback. Production transaction accumulation is unchanged.
- Removed unused XStream serializer setup from configuration tests, migrated mocks to Mockito-Kotlin and added the test dependency. Restricted the properties-only Spring test application to property binding; full SenderConfiguration selection remains tested by ApplicationContextRunner.
- Final Maven run: ./mvnw -o -pl integration/common/taskpool-sender '-Dtest=*Test,*ITest' test: 29 passed, zero failures/errors/skips. Log: /tmp/polyflow-taskpool-sender-native-tests.log.
- Required module Detekt passed: /tmp/polyflow-taskpool-sender-native-detekt.log. git diff --check passed.
- ADR-019 and the Taskpool Sender reference guide document callback API changes. These fixes remain uncommitted. No full-reactor success is claimed; stored events, tokens, disabled upcasters and sagas are untouched.

## Collector property-test serializer cleanup (2026-12-16)

- Removed the unused Framework 4 Serializer/XStreamSerializer test bean and imports from CamundaTaskpoolCollectorPropertiesExtendedTest. No replacement converter or legacy dependency was introduced; production collector configuration is unchanged.
- Retained all three property scenarios and their assertions. Removed the duplicate Mockito mock import and used the existing Mockito-Kotlin helper for the enricher mock.
- ./mvnw -o -pl integration/camunda-bpm/taskpool-collector test passed: 17 tests, zero failures/errors/skips, including all 3 affected property-context tests. Main and all test sources compile; runtime engine integration tests were not run by this unit-test command. Log: /tmp/polyflow-collector-native-test-wiring.log.
- Required module Detekt passed: /tmp/polyflow-collector-native-detekt.log. git diff --check passed.
- ADR-020 and the Framework 5 migration guide document the property-test setup. The change remains uncommitted with prior migration work. No full-reactor success is claimed.

## Engine-support gateway smoke tests (2026-12-16)

- Replaced removed DefaultCommandGateway.builder() calls in the autoconfiguration smoke test and its starter counterpart with explicitly typed CommandGateway mocks. These tests retain real engine-support/Camunda/Spring configuration and sender-presence assertions; command dispatch is tested in the sender modules.
- Added @Autowired to both sender parameters in each test so Spring resolves the real configured beans. Added multiline KDoc for test application/gateway setup.
- ./mvnw -o -pl integration/camunda-bpm/springboot-autoconfigure,integration/camunda-bpm/springboot-starter '-Dtest=*ITest' test passed: 2 integration tests total, zero failures/errors/skips. Both contexts start the actual Camunda engine against in-memory H2. Log: /tmp/polyflow-engine-support-native-smoke-tests.log.
- Autoconfiguration module Detekt passed. The starter's standard target fails because src/main/kotlin does not exist; its production module contains resources only. A compile phase resolved the reactor-only autoconfiguration dependency, but does not address the missing source path.
- Checked both changed test source directories directly with cached Detekt CLI 1.23.8 and the repository detekt.yml: passed, zero code smells. Log: /tmp/polyflow-engine-support-native-test-detekt.log. Temporary CLI dependency classpath setup is outside the repository in /tmp/polyflow-engine-support-detekt; no build configuration or source scaffolding was added to the repository.
- git diff --check passed. ADR-021 and the Framework 5 migration guide document the setup. Changes remain uncommitted. No full-reactor success is claimed.

## JPA view native timestamp and entity wiring (2026-12-17)

- Fixed production and test-facade Timestamp imports to org.axonframework.messaging.eventhandling.annotation.Timestamp. Main Kotlin compilation and kapt now pass.
- Removed the stale DeadLetterEntry import/entity-scan entry from production and integration-test configuration. Selected OSS 5.4.3 artifacts contain no such entity; the official 5.4 module catalog and DLQ migration guide identify the separate io.axoniq.framework DLQ module. Repository search found no DLQ bean, enqueue policy or enabling property. No distribution switch, queue implementation, Liquibase change or stored-data rewrite was introduced.
- Retained token/projection entity scanning. Removed obsolete XStream/Serializer and unused saga-store wiring from the JPA test application; its in-memory EventStorageEngine is exposed through the native interface. Caller has confirmed there are no sagas.
- Ported integration-test response/update payload reads to explicit native typed access and non-generic subscription messages, preserving assertions. Revision events now use explicit message types/metadata and native ProcessingContext publishing within a unit of work. All test sources compile, including database integration tests.
- Added two actual annotated-handler dispatch regressions covering created/updated message timestamps, revision metadata and rejection of older events. The tests use native AnnotatedEventHandlingComponent resolution rather than calling handlers directly.
- ./mvnw -o -pl view/jpa test passed: 27 unit tests, zero failures/errors/skips. Includes the 3 query-update helper tests that were previously checked only in isolation. Log: /tmp/polyflow-jpa-native-tests.log. Database/Testcontainers integration tests were compiled but not executed by this command.
- Required module Detekt passed: /tmp/polyflow-jpa-native-detekt.log. git diff --check passed.
- ADR-022, JPA reference documentation and service configuration documentation describe native entity scanning and the unsupported DLQ runtime in this OSS setup. Existing DEAD_LETTER_ENTRY table definitions/rows are preserved and do not imply an active queue. Existing DLQ replay/compatibility requires separate supported implementation work.
- User created checkpoint commit 650823dd6 between earlier turns; these JPA fixes remain uncommitted alongside subsequent sender/test fixes. No full-reactor success is claimed.

## Mongo view native processor and explicit token store (2026-12-17)

- Identified the unavailable Framework 4 Mongo extension as a storage-boundary blocker. The official comparison lists native Mongo tokens only in licensed Axoniq 5.5+, outside selected OSS Framework 5.4.3. Caller chose to retain Mongo projections and require an application-provided durable TokenStore.
- Removed obsolete Axon Mongo template/token-store factories and Serializer references. Added native axon-spring dependency for processor configuration; no synchronous Mongo driver was added to production dependencies. Existing container cleanup requires mongodb-driver-sync only in test scope.
- Added the required named mongoViewTokenStore dependency and public TOKEN_STORE constant. Generic/default token stores do not implicitly supply this named dependency. Reject the known InMemoryTokenStore implementation; durability of custom/decorated application stores remains the application's responsibility.
- Registered the explicit native pooled-streaming processor under the existing io.holunda.camunda.taskpool.view.mongo.service name and matching handler namespace. Bind exactly the supplied store. Ported replay to native module/named StreamingEventProcessor lookup and shutdown-reset-start future composition, failure propagation and a 30-second bound.
- Updated Mongo test context to native Configuration and a named token-store mock. Removed obsolete XStream and unused legacy Axon MongoTemplate test injection. Kept all Mongo projection/change-tracking logic and container profiles intact.
- Final ./mvnw -o -pl view/mongo test passed: 19 unit tests, zero failures/errors/skips. Includes 2 native processor/store-selection tests and 2 replay lifecycle tests; all integration test sources compile, but database/container integration tests were not run. Log: /tmp/polyflow-mongo-native-tests.log.
- Required module Detekt passed: /tmp/polyflow-mongo-native-detekt.log. git diff --check and POM XML parsing passed.
- ADR-023 and Mongo component/configuration documentation record the required bean, original processor identity, unchanged old token documents and deployment token-position/replay assessment. indexes.token-store remains bindable but the supplied store manages indexes. No stored token/event/projection data was migrated or deleted; no fallback store is silently created.
- Changes remain uncommitted. No full-reactor success is claimed.

## Full integration-test attempt (2026-12-17)

- Ran the requested ./mvnw integration-test failsafe:verify -Pitest -T4 -Dstyle.color=always. Build failed after 5m28s in engine-client and Liquibase. Log: /tmp/polyflow-full-integration-tests.log.
- Engine-client property integration context lacked the native processor's mandatory tokenStore. Added an explicitly test-only InMemoryTokenStore to its existing component-scanned test application. Focused CamundaEngineClientPropertiesITest passed (one test); module Detekt passed. ADR-014 and the migration guide document the fixture requirement. Production token-store configuration is unchanged.
- Liquibase H2 (3), MariaDB (2), PostgreSQL (2), and SQL Server (2) integration tests passed. Oracle core/view both failed before provisioning with ORA-12514: service xepdb1 not registered. A focused Oracle rerun reproduced both errors; no schema or container configuration was changed. Retry log: /tmp/polyflow-oracle-provisioning-itest.log.
- Mongo integration suites passed all 40 tests (16 change-stream, 16 event-handler, 8 repository extension). Several downstream reactor modules were skipped after failures, including JPA; this is not full integration-test success.
- Fixture fix and documentation remain uncommitted. git diff --check passed.

## Engine-client test configuration isolation (2026-12-17)

- Reproduced CI's BeanDefinitionOverrideException: component scanning discovered the integration-test application's tokenStore alongside the extended property's own tokenStore.
- Moved the integration-only bean into an unannotated nested configuration imported explicitly by CamundaEngineClientPropertiesITest. Retained real component scanning and separate stores for both contexts; no bean overriding enabled.
- ./mvnw -o -pl integration/camunda-bpm/engine-client '-Dtest=*Test,*ITest' test passed all 6 tests, including both property contexts. Module Detekt and git diff --check passed. Updated ADR-014 and migration documentation; changes remain uncommitted.

## JPA token mask baseline (2026-12-18)

- Reproduced TaskRepositoryITest startup failure: Hibernate requires mask in token_entry. Added non-null integer MASK to the five fresh-install event-processing baselines, preserving shared core/view changeset identity. No defaults, existing-row updates or token resets.
- Added column checks to shared core/view provisioning tests. Explicit Failsafe verification passed all 9 tests on H2, MariaDB, PostgreSQL and SQL Server. Oracle was not rerun due to its previously reproduced service-registration failure. Log: /tmp/polyflow-token-mask-provisioning-verified.log.
- Updated Liquibase artifact installed locally; TaskRepositoryITest passed all 25 tests with Hibernate validation enabled. Log: /tmp/polyflow-jpa-task-repository-mask-itest.log. Detekt passed for the Liquibase module; git diff --check passed.
- Initial provisioning assertion used an uppercase table name that MariaDB rejected; corrected to the existing lowercase table name. One verification attempt hit Kotlin daemon EOFException; retry passed.
- ADR-024 and migration documentation explain fresh-install scope and existing baseline checksum implications. Existing databases still need explicit mask population and serialized-token compatibility assessment; no stored data was migrated. Changes remain uncommitted.

## JPA contextual query emitters (2026-12-18)

- Caller approved resolving event-processor recipe B4. Removed constructor-injected QueryUpdateEmitter from all four JPA projection services; event handlers receive the native contextual emitter and pass it through update helpers. Updated the JPA-local DataEntryEventHandler contract, transactional facade and direct tests.
- Added runtime axon-spring-boot-starter in test scope: starter-test does not transitively provide runtime auto-configuration. No custom global emitter or gateway factory was retained. Revision test uses native client timeout instead of removed axon-gateway properties. Corrected stale task test update count: four task changes times ten query types plus two data changes times four query types equals 48.
- Unit tests passed all 27 tests, including native timestamp/emitter parameter resolution. Final integration-test failsafe:verify with service suites and TaskRepositoryITest passed all 70 tests, including all 3 revision-support tests. Log: /tmp/polyflow-jpa-context-emitter-final-itests.log. Final module Detekt passed; git diff --check passed. No full-reactor success is claimed.
- ADR-025 and migration guide document contextual emitters and test runtime wiring. No storage/schema changes in this step. Changes remain uncommitted.
