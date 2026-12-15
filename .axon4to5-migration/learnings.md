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
