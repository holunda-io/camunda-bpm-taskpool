# Axon Framework 4 → 5 migration — consolidated progress

Last consolidated: **2026-12-21**. Verification below records earlier runs,
primarily through 2026-12-18; no new build was run during this consolidation.

## Resume here

The main code/API adaptations listed below are implemented and have focused
verification. The complete migration is **not established as production ready**:
historic-event compatibility, existing-token upgrades/cutover and complete reactor
verification remain open. Do not resume from the original pending recipe queue.

1. Resolve Oracle service registration (`ORA-12514`, `xepdb1`) and rerun provisioning.
2. Run the complete reactor with the current tree and investigate remaining failures:
   `./mvnw integration-test failsafe:verify -Pitest -T4 -Dstyle.color=always`.
3. Design and verify historic-event conversion before replaying old stores.
4. Establish deployment-specific durable token storage and existing-token migration.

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
| Mongo view | Native processor/replay wiring, original processor identity, explicit required durable `mongoViewTokenStore`. Mongo projections retained. |
| Test configuration | Removed unused legacy serializer/metrics/saga beans; isolated test token stores; updated engine-support gateway mocks. |
| Liquibase | Fresh-install token baselines include MASK in five dialects; existing database upgrades are not implemented. |

## Recorded verification

Separate runs; do not sum overlapping suites or interpret this as a green full reactor.

| Area | Latest recorded focused outcome |
| --- | --- |
| Datapool / Taskpool core | 20 / 60 tests passed. |
| Datapool / Taskpool sender | 12 / 29 tests passed. |
| View API / client / simple view | 52 / 9 / 51 tests passed. |
| JPA view | 27 unit tests and 70 service/repository integration tests passed; the 70 include all three revision-support cases and 25 task repository cases. |
| Mongo view | 19 unit tests and 40 projection/repository integration tests passed. Durable token restart/cutover was not proven. |
| Liquibase | Nine provisioning tests passed across H2, MariaDB, PostgreSQL and SQL Server after MASK baseline changes. Oracle remains unverified. |
| Engine-client | Six tests passed together, including both property-test contexts. |
| Collector / engine support | 17 collector unit tests and two real Spring/Camunda smoke tests passed. |
| Detekt | Changed-module checks recorded in the archive; starter module needed direct test-source CLI checking because its standard target had no main Kotlin directory. |
| Full integration reactor | Earlier run failed in engine-client and Oracle provisioning. Engine-client was subsequently fixed and tested; no successful full rerun is recorded. |

## Deferred or unsupported

- Upcasters and their tests remain commented out; historic XML/JSON transformations are unavailable.
- Mongo token backend selection, durability and token-position cutover belong to the application; old Mongo token documents are not automatically read or migrated.
- Existing JPA tokens still need MASK population, serialized-token compatibility and Liquibase checksum handling.
- Durable snapshot storage and Framework 4 snapshot compatibility have not been established; the default is in memory.
- No active replacement DLQ; preserved tables do not provide queue processing or replay.
- First-event-only repository no longer provides its old read optimization and does not support strict deletion or snapshots.
- Boot 4, licensed Axoniq modules, DCB/workflow redesign and automatic stored-data migration are outside the agreed implementation scope.

Decisions are documented in ADR-011 through ADR-026. The open-items page is the
consolidated deployment-facing inventory; this file records implementation and
verification status. The historical archive preserves decisions and earlier
failures without treating them as current blockers.
