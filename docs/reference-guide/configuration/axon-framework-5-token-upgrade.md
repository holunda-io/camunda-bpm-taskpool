# Opt-in JSON token upgrade

The `polyflow-liquibase` module provides a separate offline upgrade for a limited
set of existing relational Axon 4 token rows. Run the
[token preflight](axon-framework-5-token-preflight.md) first. This tool changes
`TOKEN_ENTRY`; it does not upgrade stored events, snapshots, Mongo token documents
or projection data. Historic-event compatibility remains a separate blocker.

## Supported scope

| Input | Behavior |
| --- | --- |
| JSON `GlobalSequenceTrackingToken` | Preserve `globalIndex` and payload bytes; normalize declared class name. |
| JSON `GapAwareTrackingToken` | Preserve index, gaps and payload bytes; normalize declared class name. |
| JSON `ConfigToken` in `__config[0]` | Preserve store identifier, configuration and payload bytes; normalize declared class name. |
| Absent token (`TOKEN` and `TOKEN_TYPE` both null) | Retain absence and populate segment mask. |
| XML, Java serialization, replay, merged, multi-source or custom tokens | Block the whole upgrade. No rows are skipped or reset. |
| Any non-null `OWNER`, even an expired claim | Block. Release claims using the old application before migration. |
| Incomplete segment layout, conflicting existing mask, malformed/unfamiliar JSON | Block. Investigate against the old store; do not delete rows to make validation pass. |

JSON validation rejects unknown/duplicate fields, trailing content, invalid
positions/gaps and payloads exceeding one MiB. It parses JSON trees and does not
load application classes. Custom serializers may produce unsupported shapes even
for these declared token types. Matching these shapes does not prove that the
underlying event source has compatible positions or that historic events can be read.

Masks come from each processor's **complete segment set**. For example, segment
IDs `0,1,2` receive masks `3,1,3`. Assigning zero to every segment is incorrect.
The upgrade accepts old and current Framework 5 type names for supported tokens.
It preserves processor names, segment IDs, owner values, timestamps and raw token
payloads; only masks and declared type names change.

## Rehearse on synthetic data

From the repository root:

```shell
./mvnw -pl integration/common/liquibase -Dtest=TokenStoreUpgradeTest test
```

This imports the authentic Axon 4 export into disposable H2 databases. The
positive case selects supported JSON processors in its test setup. The original
mixed-format fixture deliberately fails validation. Removing unsupported rows is
only a test arrangement, never an operational migration procedure.

The database integration suites exercise native schemas, JDBC LOB handling,
mask population and Framework 5 JPA token reads on H2, MariaDB, PostgreSQL, SQL
Server and Oracle:

```shell
./mvnw -pl integration/common/liquibase \
  integration-test failsafe:verify -Pitest
```

Verification on 2026-12-23: the full integration reactor passed, including all
16 Liquibase integration tests across these five databases, 82 JPA view tests
and 40 Mongo view tests. The focused Liquibase suite passed 25 unit tests; module
Detekt also passed.

These tests establish behavior for generated samples, not readiness for an
uninspected deployment or end-to-end processor cutover against an old event store.
The cross-database read test disables Hibernate schema management. In particular,
the retained H2 Polyflow baseline uses `VARBINARY` for payloads while the native
entity expects `BLOB` under strict Hibernate validation. This upgrade does not
alter that payload-column type. Applications enabling strict schema validation
must assess that difference separately; successful token reads do not prove that
all schema validators accept a legacy schema.

## Inspect and execute against a deployment copy

1. Back up the database and rehearse restoring it. Inspect the deployment's
   Liquibase history and serializer customizations. Use a consistent database
   copy for the first run.
2. Stop **all** processors using this token table, release their claims through
   Axon 4, and keep every writer stopped through validation, migration and cutover.
   Do not clear owners or assume an expired timestamp makes a claim safe.
3. Run `TokenStoreUpgrade.plan(connection, schema)` with read-only credentials.
   Review **every** `problems` entry and the planned masks/type names. A successful
   plan makes no writes and does not authorize an online upgrade.
4. On the stopped database copy, execute the standalone changelog below with the
   explicit acknowledgement. Supply the JDBC driver and the module's runtime
   dependencies, including Liquibase and Jackson. Configure the intended schema
   consistently for the JDBC connection and Liquibase.
5. Verify masks, type names, unchanged payloads/positions and native token reads.
   Establish historic-event readability and processor recovery separately before
   allowing application startup. Repeat the rehearsed procedure on the deployment
   only under its normal operational approval process.

Programmatic example for a dedicated offline harness:

```kotlin
import io.holunda.polyflow.liquibase.migration.TokenStoreUpgrade
import liquibase.Contexts
import liquibase.LabelExpression
import liquibase.Liquibase
import liquibase.database.DatabaseFactory
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor

offlineDataSource.connection.use { connection ->
  // Configure the transaction required by the driver for LOB reads.
  // PostgreSQL OID payloads require a transaction.
  connection.autoCommit = false
  val plan = TokenStoreUpgrade.plan(connection)
  require(plan.problems.isEmpty()) { plan.problems.joinToString("\n") }
  connection.rollback() // finish inspection before Liquibase owns transactions
  val database = DatabaseFactory.getInstance()
    .findCorrectDatabaseImplementation(JdbcConnection(connection))
  Liquibase(
    "db/changelog/polyflow/polyflow-axon5-token-upgrade.xml",
    ClassLoaderResourceAccessor(),
    database
  ).use { migration ->
    migration.setChangeLogParameter("polyflow.axon5.tokens.processors-stopped", "true")
    migration.update(Contexts(), LabelExpression())
  }
}
```

The acknowledgement defaults to `false`. The changelog validates the entire
table before token DDL, adds nullable `MASK` if needed, revalidates and populates
masks/types, then adds `NOT NULL`. Liquibase records these separate steps. Normal
core/view startup does not invoke this populated-store upgrade. It adds `MASK`
automatically only to empty legacy token tables, and blocks populated stores
without it or stores left with nullable `MASK`.

## Failure, retry and Liquibase history

The tool never deletes tokens, resets processors, moves events, clears checksums
or rewrites existing changelog records. Updates check the prior timestamp, owner,
type and mask. These checks do not detect arbitrary external payload writes;
quiescence remains mandatory. Database-specific DDL may commit independently, so
a failed run can leave a nullable `MASK` column. Inspect the failure and database
state before retrying. Schema steps tolerate an existing column/constraint;
population accepts already-correct masks and current supported type names.

There is no automatic rollback. Before restarting the old application after an
aborted cutover, restore a verified backup and its matching Liquibase history.

`MASK` is now a shared schema-evolution changeset, rather than a modification of
the old event-processing baseline. Both deployment masters use one logical path
so a monolith applies it once. Removing the earlier direct `MASK` baseline edit
restores that portion of the old baseline, but does **not** solve every historic
checksum variant. MariaDB also has earlier table-casing and BLOB changes; deployments
that recorded those or intermediate migration baselines need explicit history and
schema review. Do not use blanket checksum clearing as an upgrade procedure.
A minor/major release is required before publishing this schema evolution; the
current development version is unchanged. Decision: ADR-034 in the source repository.
