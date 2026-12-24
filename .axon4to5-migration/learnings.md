# Axon Framework 4 → 5 Migration — Learnings

Append-only. One dated entry per fired Learning Trigger — see the canonical list and the governing
rule (*capture any surprise that helps the next recipe run more smoothly*) in
`references/recipes/DEFAULT.md § Learning Triggers`. Read on demand — `progress.md` is the source of
truth for state.

```
## YYYY-MM-DD — <one-line headline>
**Recipe:** axon4to5-<component>      (or `—` for orchestrator / debug-loop learnings not bound to a recipe)
**Trigger:** <tag from § Learning Triggers, or other:<short-tag>>
**Where:** `<fqn>` | `<file:line>` | `<module>` | project-wide      (best-effort location — NEVER blank)
**Surprise:** what was unexpected.
**Resolution:** what was done. Link to commit `<sha>` if applicable.
```

---

## 2026-12-15 — Kotlin compilation requires access outside the workspace
**Recipe:** —
**Trigger:** project-shape
**Where:** project-wide
**Surprise:** The first Maven compile failed before source compilation because Kotlin writes daemon files under ~/.local/share/kotlin, outside the sandbox.
**Resolution:** Requested the required Maven escalation; compile diagnostics are in /tmp/polyflow-af5-compile.log.

## 2026-12-15 — OpenRewrite left event annotation imports unresolved
**Recipe:** axon4to5-aggregate
**Trigger:** compile-error
**Where:** core/datapool/datapool-event
**Surprise:** The baseline compile stops in kapt with `NonExistentClass cannot be converted to Annotation` for DataEntry event classes, before core aggregates can compile.
**Resolution:** Inspect the rewritten Event/EventTag imports and the event module dependency set before proceeding with aggregate verification.

## 2026-12-15 — Parent Surefire configuration overrides no-test flags
**Recipe:** —
**Trigger:** project-shape
**Where:** bom/parent/pom.xml:415
**Surprise:** The inherited literal `<failIfNoTests>true</failIfNoTests>` defeats `-DfailIfNoTests=false` in reactor runs with a focused test selector, stopping in a prerequisite module.
**Resolution:** Install prerequisite modules with tests skipped, then invoke focused tests using the owning module POM. For this Kotlin project, use the isolated-test helper's documented single-test-class fallback without Java-only source profiles.

## 2026-12-15 — Datapool and variable events need derived stream identities
**Recipe:** axon4to5-aggregate
**Trigger:** investigation
**Where:** core/datapool/datapool-event and core/taskpool/taskpool-event
**Surprise:** OpenRewrite tagged entryType and the entire SourceReference instead of the aggregate identities used by these modules. It also left some Revision annotations in event classes.
**Resolution:** Inspect the selected release's AnnotationBasedTagResolver and EventTag sources. Add annotated non-getter methods for the composite Datapool identity and process-instance ID, retain payload shape, and replace remaining event revisions with Event versions.

## 2026-12-15 — Taskpool command annotation imports are incomplete
**Recipe:** axon4to5-aggregate
**Trigger:** compile-error
**Where:** core/taskpool/taskpool-api
**Surprise:** After Datapool events compile, kapt fails on Taskpool command classes with `NonExistentClass cannot be converted to Annotation`.
**Resolution:** Inspect command annotation imports and dependencies before verifying Taskpool event routing.

## 2026-12-15 — Maven profile build model restricts output settings
**Recipe:** axon4to5-aggregate
**Trigger:** project-shape
**Where:** core/taskpool/taskpool-event/pom.xml
**Surprise:** The temporary Kotlin verification profile used outputDirectory directly under its build element; Maven rejects that field in profile BuildBase.
**Resolution:** Remove the unsupported output settings and retain the standard output locations. Scope Kotlin compilation through temporary sourceDirs as documented by the isolated-test helper.

## 2026-12-15 — Kotlin sourceDirs retains the project's original source root
**Recipe:** axon4to5-aggregate
**Trigger:** compile-error
**Where:** core/taskpool/taskpool-event/pom.xml
**Surprise:** The temporary profile's sourceDirs configuration compiles both the copied event and original module sources, causing redeclaration and exposing the preexisting missing upcaster APIs.
**Resolution:** Inspect Kotlin Maven source-root handling and isolate the profile's main source root before rerunning. Preserve every original upcaster and test.

## 2026-12-15 — Open-source Framework 5 has no replacement upcaster chain
**Recipe:** axon4to5-aggregate
**Trigger:** blocker
**Where:** core/taskpool/taskpool-event and core/datapool/datapool-core
**Surprise:** The selected 5.4.3 artifacts contain no SingleEventUpcaster, IntermediateEventRepresentation, SimpleSerializedType or EventUpcasterChain. The documented replacement is io.axoniq.framework:axoniq-message-transformation, outside the user's selected open-source distribution. Polyflow's existing transformations rename event types, repair XStream XML and add Camunda variable maps; converter defaults have not been proven equivalent.
**Resolution:** User explicitly chose to keep open-source Axon Framework and assess the blocker. Preserve all original upcasters and fixture assertions. Record the compatibility requirements in docs/reference-guide/configuration/axon-framework-5-migration.md and defer a custom replacement to a separate design. No stored data is touched.

## 2026-12-15 — Scoped event verification requires changing both Maven roots
**Recipe:** axon4to5-aggregate
**Trigger:** investigation
**Where:** core/taskpool/taskpool-event
**Surprise:** Kotlin 2.5 KotlinCompileMojoBase.getSourceFilePaths unconditionally adds project.compileSourceRoots to configured sourceDirs, so the helper's sourceDirs-only strategy does not isolate this project.
**Resolution:** Temporarily point the module's Maven main/test source roots at copied scoped sources and use the per-target Kotlin profile for compile/test. The expanded slice compiles and both routing/version tests pass. Remove both temporary build-root overrides and the profile afterward; keep production upcasters visible to normal builds.

## 2026-12-15 — Migration checkpoint has an additional Maven model blocker
**Recipe:** —
**Trigger:** compile-error
**Where:** bom/parent/pom.xml, integration/common/liquibase/pom.xml, view/jpa/pom.xml, view/mongo/pom.xml
**Surprise:** The current migration tree selects Spring Boot 4.2.0. Maven cannot load the full reactor because the old Testcontainers artifact coordinates no longer have managed versions in several modules; even a reactor-wide Detekt invocation stops at model validation.
**Resolution:** Run the required Detekt command separately against each changed Kotlin module POM, record failures, and checkpoint the existing incomplete migration as explicitly requested. Do not mix unrelated dependency repairs into temporarily disabling upcasters.

## 2026-12-15 — Caller explicitly deferred historic-event compatibility
**Recipe:** —
**Trigger:** other:caller-scope-change
**Where:** Taskpool and Datapool upcaster packages
**Surprise:** The caller requested checkpointing the incomplete migration and temporarily commenting out the upcasters rather than implementing a compatibility layer now.
**Resolution:** Checkpoint 51d46b97a preserves the existing migration including Spring Boot 4.2.0. Comment all 15 upcaster/helper/test source files and Datapool registration, retaining their exact original lines and assertions for restoration. Document the temporary loss of historic-event transformation in ADR-012 and the reference guide. The full Taskpool event module passes clean test with 3 active tests; the commented tests are not counted.

## 2026-12-15 — Datapool Core reaches a Kotlin annotation compilation failure
**Recipe:** —
**Trigger:** compile-error
**Where:** core/datapool/datapool-core
**Surprise:** A standalone compile after disabling upcasters fails in Kotlin kapt with `IllegalStateException: Unsupported compile-time value CALL ... <get-java> ... kotlin.String`, before normal source diagnostics. The existing rewritten entity stereotype uses Java-class expressions in Kotlin annotation arguments.
**Resolution:** Record the separate preexisting annotation-migration blocker without expanding the caller's checkpoint/upcaster task. The Datapool Core Maven Detekt goal is also blocked by the missing local polyflow-liquibase snapshot. Log: /tmp/polyflow-af5-without-datapool-upcasters-compile.log.

## 2026-12-15 — Kotlin class literals remove the kapt annotation crash
**Recipe:** axon4to5-aggregate
**Trigger:** api-shape
**Where:** DataEntryAggregate, TaskAggregate, ProcessDefinitionAggregate, ProcessInstanceAggregate
**Surprise:** The migrated Java-style `idType = String::class.java` expression is not a valid Kotlin annotation constant and causes Kotlin 2.5 kapt to throw an internal Unsupported compile-time value exception.
**Resolution:** Change all four annotations to `idType = String::class`; retain .java for ordinary Java API calls. Datapool kapt now emits `idType = java.lang.String.class` in its Java stub and proceeds to regular Kotlin compilation. The remaining compile errors concern unmigrated repository/snapshot/AggregateLifecycle APIs and are outside this syntax fix. Compiler validation covers the type-system guarantee; no redundant runtime test is added.

## 2026-12-15 — Engine-client property tests have duplicate event sinks after migration
**Recipe:** —
**Trigger:** project-shape
**Where:** integration/camunda-bpm/engine-client/CamundaEngineClientPropertiesExtendedTest
**Surprise:** Removing the obsolete test serializer/metrics declarations fixes compilation, but the context then fails because both the migrated mock `eventBus: EventSink` and Framework 5's EventStore satisfy EventSink. EventGateway cannot choose between them.
**Resolution:** Remove the redundant EventSink mock from this property context; retain the service mocks and every original property assertion. Framework 5 supplies the EventStore/EventSink through its normal configuration.

## 2026-12-15 — Engine-client property context starts a Framework 5 streaming processor
**Recipe:** —
**Trigger:** project-shape
**Where:** integration/camunda-bpm/engine-client/CamundaEngineClientPropertiesExtendedTest
**Surprise:** After removing the duplicate sink, Framework 5 startup requires a TokenStore for the TaskEventHandlers namespace. The component scan reaches the test SpringBootApplication and its Axon auto-configuration; binding property assertions therefore starts messaging infrastructure too.
**Resolution:** Supply an in-memory token store in the test configuration so the real context can start without persistence infrastructure. Keep every original property assertion and do not alter production processor settings.

## 2026-12-15 — Gateway extension 2.1.0 is binary-incompatible with Framework 5
**Recipe:** axon4to5-query-gateway
**Trigger:** investigation
**Where:** view/view-api, view/view-api-client, view/simple
**Surprise:** The resolved dependency tree combines axon-gateway-extension 2.1.0 (compiled against Axon 4.9.4) and axon-messaging 5.4.3. javap confirms revision helpers expose removed MetaData types, the custom response type extends the removed ResponseType SPI, and RevisionAwareQueryGateway extends Axon 4's DefaultQueryGateway.
**Resolution:** Caller first requested assessment, then explicitly authorized removing the dependency. Move revision value types into Polyflow's view API, retain the projectionRevision/queryTimeout keys and seconds-based timeout, and use native Framework 5 query/response/subscription APIs. Revision waits must retain filtering, timeout and cancellation behavior.

## 2026-12-15 — GenericMessage constructor nullability differs from Metadata
**Recipe:** axon4to5-query-gateway
**Trigger:** compile-error
**Where:** view/view-api-client/DataEntryQueryClient.kt
**Surprise:** Kotlin rejects passing Framework 5 Metadata directly to the three-argument GenericMessage constructor: Metadata exposes nullable string values while that constructor requires Map<String, String>.
**Resolution:** Materialize the revision request's known non-null metadata values as a non-null map before constructing the native message. Do not reintroduce Axon 4 GenericMessage or MetaData.

## 2026-12-15 — Framework 5 message payload access is nullable
**Recipe:** axon4to5-query-handler
**Trigger:** compile-error
**Where:** view/simple/src/test
**Surprise:** The existing tests assumed a generic QueryResponseMessage payload property. Framework 5 responses are non-generic, and payloadAs(Class) returns a nullable result, so the migrated tests cannot dereference it without checking presence.
**Resolution:** Read each expected payload using its concrete class and require presence in tests that already asserted populated results. Keep explicit null assertions for missing entries. No original data/filter/sort assertions are removed.

## 2026-12-15 — Native query dispatch rejects the old duplicate handler overloads
**Recipe:** axon4to5-query-handler
**Trigger:** project-shape
**Where:** view/simple/SimpleTaskPoolService
**Surprise:** The real Framework 5 query-bus test fails with DuplicateQueryHandlerSubscriptionException: legacy nullable and current Optional-returning methods handle the same query payload. Framework 4 response-type selection had distinguished them.
**Resolution:** Keep deprecated legacyQuery methods callable directly, but register only the current Optional-returning query handlers. Verify missing-task results through the native gateway and the client.

## 2026-12-15 — Native test configuration must construct an update emitter explicitly
**Recipe:** axon4to5-query-handler
**Trigger:** investigation
**Where:** view/simple/NativeQueryDispatchTest
**Surprise:** MessagingConfigurer alone does not publish a root QueryUpdateEmitter component; the first real-bus test cannot construct its data-entry projection by fetching one.
**Resolution:** Construct SimpleQueryUpdateEmitter from the native query bus, message type resolver and message converter in the test. This keeps update delivery real rather than mocking the revision-critical path.

## 2026-12-15 — Native update emitters require an active processing context
**Recipe:** axon4to5-query-handler
**Trigger:** compile-error
**Where:** view/simple/NativeQueryDispatchTest
**Surprise:** SimpleQueryUpdateEmitter's constructor requires a non-null ProcessingContext; a native test cannot supply null as older event-emitter patterns allowed.
**Resolution:** Inspect the selected release's unit-of-work API and run emitted updates through a real processing context for the end-to-end subscription test.

## 2026-12-15 — JPA view still has a separate legacy dead-letter entity scan
**Recipe:** axon4to5-event-processor
**Trigger:** compile-error
**Where:** view/jpa/PolyflowJpaViewConfiguration
**Surprise:** A follow-up compile after migrating the JPA revision-helper imports stops during kapt at the existing EntityScan reference to DeadLetterEntry. This is separate from the gateway-extension dependency and query metadata replacement.
**Resolution:** Record the unresolved JPA configuration migration without reintroducing the removed dependency or altering dead-letter persistence in this query-focused change. The View API, query client and simple-view production modules compile successfully.

## 2026-12-15 — Kotlin unit-of-work result needs an explicit non-null type
**Recipe:** axon4to5-query-handler
**Trigger:** compile-error
**Where:** view/simple/NativeQueryDispatchTest
**Surprise:** The unit-of-work callback's generic CompletableFuture<Void> cannot be inferred from completedFuture(null) under the selected Kotlin/JSpecify signatures.
**Resolution:** Use Unit as the test unit-of-work result and completedFuture(Unit); the test only needs to await event processing and commit.

## 2026-12-15 — Native revision support is verified without the external gateway extension
**Recipe:** axon4to5-query-gateway
**Trigger:** other:verified-removal
**Where:** view/view-api, view/view-api-client, view/simple, view/jpa/update
**Surprise:** The extension's responsibilities included metadata construction, custom response wrapping, revision-aware subscription waits and response-type-based legacy query routing. Removing just the dependency or changing import prefixes would have lost these behaviors.
**Resolution:** Remove the extension/BOM property and migrate all helper imports to io.holunda.polyflow.view.query. Native metadata/response helpers, revision waits, optional task results and the simple-view processor now pass 52 View API tests, 9 query-client tests and 51 simple-view tests, including a real query bus and active-unit-of-work update delivery. Detekt passes for all three modules, and filtered Maven dependency trees show no io.holixon.axon.gateway artifacts. The changed JPA query-update source and its three focused tests also pass in an isolated temporary build using byte-identical copies; full JPA compilation remains blocked by the preexisting DeadLetterEntry scan. No isolated scaffolding was added to repository POMs.

### Datapool native repository and snapshot verification (5.4.3)

- Decorating the entity repository does not replace the original repository captured by its lifecycle StateManager registration: DecoratedComponent initializes delegate lifecycle handlers as well. Use explicit repository/module registration when both entity command routing and external upsert handlers must share custom sourcing behavior.
- Native repository loadOrCreate returns a managed wrapper whose entity may remain null when the factory declines creation without an event. Creation-event append must handle that case. A no-argument factory explicitly registered by the module can also initialize a blank entity.
- The first-event-only AF4 stream shortcut cannot be copied to the native transaction source by cancelling after its first message: consume the complete source to retain the observed concurrency boundary. This preserves first-event state semantics but not the old read-performance benefit. Strict deletion requires full restored deletion state, so it cannot use first-event-only sourcing.
- InMemorySnapshotStore(Converter) copies mutable snapshot payloads; its no-arg constructor is deprecated in 5.4.3 because retained entity references can mutate stored snapshots. This selected OSS artifact still has no persistent SnapshotStore implementation.
- Jackson 3.2.3 requires shared jackson-annotations 2.22 (JsonApplyView), while Boot 3.5.16 manages annotations 2.21. Aligning that shared artifact fixes snapshot serialization without changing the Boot version. Verify real snapshot store/load, not only snapshot policy registration.
- Expose the EventStorageEngine interface from Spring test @Bean methods: native snapshot-source decoration changes the concrete storage-engine implementation and fails when the bean advertises InMemoryEventStorageEngine.
- Native test resources can be registered as components (e.g. DeletionStrategy); configuration parameter resolution then precedes the fixture's failing resource fallback.

### Taskpool managed repository access (2026-12-16)

- For ordinary Spring event-sourced entities without custom repository behavior, retain @EventSourced discovery and remove AF4 repository builder beans. External handlers can resolve the same registered repository through StateManager.
- A native load may produce a managed wrapper with null entity state. External create-or-update handlers can emit the first event through an empty aggregate while the repository's live subscription reconstructs the managed state. Add @EntityCreator sourcing constructors; do not make all missing-state instance commands implicitly valid.
- The Framework 5.4.3 Repository interface is sealed. Mockito tests should mock the concrete EventSourcingRepository implementation rather than the sealed base interface.
- Native AxonTestFixture has no expectState callback. Preserve state assertions by completing the command and reading the entity through StateManager in an explicit unit of work. Do not discard state assertions during migration.
- Framework 5 EventSink has no subscription API. Integration tests subscribe to EventBus with the (messages, context) callback, return its completion future and cancel the Registration after each test.

### Datapool sender native outcomes (2026-12-16)

- Native CommandGateway.send returns CommandResult; its result-message future completes exceptionally for command errors. Use the exception as Throwable for custom error callbacks instead of the removed exceptional-result SPI. Native CommandResultMessage has no payload type parameter.
- Sequential future composition can preserve callback order and continue after failed command results. Start the first dispatch outside thenCompose when immediate dispatch errors must remain visible to the caller/surrounding transaction; otherwise CompletableFuture absorbs that synchronous error.
- GenericCommandResultMessage(Message) retains successful result identity, metadata and payload. Wrap raw commands before gateway dispatch when callbacks need to receive the same sent command-message instance.
- Kotlin sees nullable values on Metadata while native command-message constructors require Map<String,String>. Validate/copy metadata entries explicitly, rather than silently dropping nulls or encoding a null string.
- Sender property-binding tests should use explicit SpringBootConfiguration/EnableAutoConfiguration and property imports when they do not supply a command gateway; broad component scanning also starts the real sender configuration.

### Taskpool sender callback verification (2026-12-16)

- Taskpool Sender's independent gateway wrapper requires the same future/result migration as Datapool Sender; migrating one module does not remove the other's old callback SPI usages.
- Preserve the original real task payload sequence when replacing callback-mocking tests with controlled FutureCommandResult instances. Verify command-result failure continuation and immediate dispatch failure propagation independently.
- An unused XStream Serializer bean in sender configuration tests can be removed: sender components use command gateways and Jackson payload mapping, not the Framework 4 Serializer SPI.

### Collector property-test wiring (2026-12-16)

- CamundaTaskpoolCollectorPropertiesExtendedTest's eventSerializer bean was unused by collector property binding and mocked sender injection. Removing the bean and legacy imports is sufficient; a replacement converter would be unnecessary setup. The existing default, overridden and excluded-listener property scenarios all pass without it.

### Engine-support smoke-test setup (2026-12-16)

- A configuration smoke test that only asserts sender availability can mock CommandGateway directly instead of constructing a real DefaultCommandGateway around a mock bus. Framework 5 removed the old gateway builder.
- Spring Boot JUnit test method parameters representing beans require explicit @Autowired in these tests. Retain the real context startup and assertions instead of omitting runtime smoke verification.
- The starter module contains resources and tests but no src/main/kotlin. The repository's fixed-input Detekt target therefore fails there; direct CLI invocation against changed tests with the same version/config verifies the edits without adding fictitious production sources or altering shared build configuration.

### JPA view timestamp and DLQ boundary (2026-12-17)

- Framework 5.4.3 Timestamp is in messaging.eventhandling.annotation, not messaging.eventhandling. A stale parameter annotation appears in kapt as @error.NonExistentClass; inspect the original Kotlin imports rather than generated stubs.
- The selected OSS axon-messaging artifact includes TokenEntry but no DeadLetterEntry. The official 5.4 module catalog lists DLQ support as io.axoniq.framework:axoniq-dead-letter-queue, and the migration guide uses io.axoniq DLQ APIs. Do not invent a classpath-compatible JPA entity or modify existing DLQ schema/data to make compilation pass.
- Native handler regression tests can build AnnotatedEventHandlingComponent from MessagingConfigurer components and dispatch through a unit of work with Message.addToContext. TimestampParameterResolverFactory resolves the actual event message's timestamp from that context. Empty handler streams return a nullable entry; map completion to Unit for executeWithResult's non-null type bound.
- Full JPA test compilation needs native typed payload reads even for database tests excluded from unit execution. Preserve their assertions and profiles while removing generic SubscriptionQueryUpdateMessage types and old GenericEventMessage constructors.
- References: https://docs.axoniq.io/axon-framework-reference/5.4/modules/ and https://docs.axoniq.io/axon-framework-reference/5.4/migration/paths/dlq/ (consulted for the selected 5.4 line).

### Mongo view persistence boundary (2026-12-17)

- OSS Framework 5.4.3 has no MongoTokenStore replacement. Official framework comparison lists native Mongo tokens in Axoniq 5.5+; its Mongo module requires a production license. Do not revive the AF4 extension or silently substitute in-memory/SQL tokens. The caller selected an explicitly supplied durable store instead.
- Require a named mongoViewTokenStore bean for the Mongo processor, bind that exact instance through EventProcessorDefinition, and preserve the original processor name. This avoids an unintentional generic token-store fallback and keeps token-location decisions with the application. Reject known InMemoryTokenStore instances and document custom-store durability responsibility.
- Keeping the processor name does not transfer token positions between backends. Existing tracking-tokens documents remain untouched and unread by this change; deployment must establish compatible token state or intentionally rebuild/replay projections.
- Removing the old synchronous Mongo factory keeps production Mongo projections reactive. Existing Testcontainers cleanup code still uses synchronous MongoClients, so its driver belongs in test scope.
- References: https://docs.axoniq.io/axon-framework-reference/5.4/framework-comparison/ and https://docs.axoniq.io/axon-framework-reference/development/mongo/.
