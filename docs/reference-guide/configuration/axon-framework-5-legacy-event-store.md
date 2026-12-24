# Legacy aggregate event-store mapping

`polyflow-liquibase` supplies opt-in JPA mappings for using Framework 5.4.3's
`AggregateBasedJpaEventStorageEngine` with Polyflow's retained Axon 4
`DOMAIN_EVENT_ENTRY` layout. These resources map storage fields; they do not
restore disabled upcasters or convert historic payloads.

## Select the mapping

Add `polyflow-liquibase` alongside your Framework 5 JPA event-store integration
and JDBC driver. Select exactly one resource for the persistence unit containing
`org.axonframework.eventsourcing.eventstore.jpa.AggregateEventEntry`:

| Database | Mapping resource |
| --- | --- |
| H2 | `META-INF/polyflow/axon4-event-store-h2.orm.xml` |
| MariaDB | `META-INF/polyflow/axon4-event-store-mariadb.orm.xml` |
| PostgreSQL | `META-INF/polyflow/axon4-event-store-postgres.orm.xml` |
| SQL Server | `META-INF/polyflow/axon4-event-store-mssql.orm.xml` |
| Oracle | `META-INF/polyflow/axon4-event-store-oracle.orm.xml` |

For Spring Boot's managed persistence unit, for example PostgreSQL:

```yaml
spring:
  jpa:
    mapping-resources:
      - META-INF/polyflow/axon4-event-store-postgres.orm.xml
    hibernate:
      ddl-auto: none
```

Include any other mapping resources your application already uses. Custom
EntityManagerFactory configurations must explicitly load this resource into the
correct persistence unit. With direct Hibernate configuration use
`configuration.addResource("META-INF/polyflow/axon4-event-store-postgres.orm.xml")`.
The resource is deliberately not named `META-INF/orm.xml`; adding the dependency
alone does not activate it or replace an application-supplied storage engine.
Select the correct datasource/schema using your existing JPA configuration.

The mappings target the supplied Polyflow baselines. Compare custom schemas and
verify the application persistence unit before deployment. Keep Hibernate schema
creation/update disabled during cutover; creating a new native event table does
not migrate old history. These resources do not provision schema or modify
Liquibase history. Use the existing core Liquibase master for the producer side.

## What is preserved

The native entity maps to `DOMAIN_EVENT_ENTRY` and its existing columns:
`GLOBAL_INDEX`, `EVENT_IDENTIFIER`, `PAYLOAD_TYPE`, `PAYLOAD_REVISION`, `PAYLOAD`,
`META_DATA`, `TIME_STAMP`, `AGGREGATE_IDENTIFIER`, `SEQUENCE_NUMBER` and `TYPE`.
Missing historic revisions remain null in storage; the native read resolver
presents null/empty revisions as `0.0.0`. Stored explicit versions pass through.
Event type names and raw payload bytes are not transformed by the mapping.

H2 retains binary payload columns; the other supplied schemas use LOB semantics
(including PostgreSQL OIDs). MariaDB retains identity generation. The other
mappings use `DOMAIN_EVENT_ENTRY_SEQ` with allocation size 50, matching the
supplied sequence increment. Before appending to an existing deployment, verify
its sequence/identity state, allocation strategy and customizations against the
old writer. Do not reset the generator or derive a new value from a partial copy.
Rehearse cutover on a consistent database copy with all old writers stopped.

Aggregate identity, sequence and type remain the native engine's single aggregate
tag and consistency boundary. The mapping does not introduce DCB or support
multiple aggregate tags. The retained table requires an aggregate identifier and
sequence number: append singly tagged aggregate events. Untagged event storage
is not enabled by these mappings. Global indexes can contain gaps; token positions remain
in the existing event store's index space. Token serialization and MASK migration
remain the separate [token upgrade](axon-framework-5-token-upgrade.md).

## Verification and limits

Verification on 2026-12-23: all 28 Liquibase unit tests, all 21 integration tests
across the five listed databases, and module Detekt passed. The JAR contains all
five explicitly selected mapping resources.

The mapping tests use retained baseline SQL and synthetic historic JSON bytes.
They exercise native sourcing and streaming, metadata and timestamps, missing
revisions, aggregate context, an append after a legacy row, stale append rejection
and streaming from the earlier token. They do not prove compatibility with
application-specific schema/sequence variants or all historic domain events.

```shell
./mvnw -pl integration/common/liquibase -Dtest=LegacyEventMappingTest test
./mvnw -pl integration/common/liquibase integration-test failsafe:verify -Pitest
```

This mapping covers the producer's aggregate event table. It does not configure
snapshot storage, map old snapshots, change projection tables, migrate Mongo
tokens or activate a DLQ. Disabled upcasters still prevent historic event renames,
XML repairs and older payload transformations from being treated as compatible.
The next step is preserving original type/version information through pre-routing
transformations, followed by domain aggregate replay tests. See
[remaining historic-event work](axon-framework-5-open-items.md) and ADR-036 in the
source repository. Reverify the mapping when changing Framework/Hibernate versions.
