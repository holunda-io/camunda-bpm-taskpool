# Trying token preflight without production data

We can generate representative data with a real Axon 4 writer. The repository
includes a synthetic fixture produced by Axon Framework **4.13.2**, plus its
standalone generator. This gives us a reproducible migration lab; it does not
establish what every deployed application stored.

## Quick start: inspect the bundled old-format data

From the repository root:

```shell
./mvnw -pl integration/common/liquibase -Dtest=Axon4TokenFixturePreflightTest test
```

This test imports the genuine old SQL export into an isolated in-memory H2
database, grants a separate reader user SELECT-only access, and calls the current
`TokenStorePreflight.inspect(connection)`. No Axon 4 classes are loaded by the
reader. It writes:

```text
integration/common/liquibase/target/axon4-token-preflight.txt
```

The report contains schema flags and token identities/types, not token payloads.
Expect `tablePresent=true`, `maskColumnPresent=false` and **36 rows**:

| Stored payload | Hint | Rows |
| --- | --- | --- |
| Jackson JSON | `JSON_LIKE` | 11 |
| XStream XML | `XML_LIKE` | 11 |
| Java serialization | `UNKNOWN` | 11 |
| No token payload | `EMPTY` | 3 |

Java serialization is deliberately UNKNOWN: preflight does not deserialize it.
Each serialization family includes global, gap-aware, replay and multi-source
tokens, an absent token and a row with an owner value. There are one-, three- and
four-segment layouts. Owner presence does not establish a live claim; token
clocks in this synthetic fixture are fixed to January 2020.

## Generate a fresh database with Axon 4

Run this separate build from the repository root, using Java 21 or later:

```shell
./mvnw -f integration/common/liquibase/src/test/fixtures/axon4-token-generator/pom.xml clean compile exec:java
```

The generator has no reactor parent and must not be added as a reactor module.
Its classpath contains Axon 4.13.2, Hibernate 6.6.53.Final, Jackson 2.19.2,
XStream 1.4.21 and H2 2.3.232. Axon 4 APIs write the actual token rows; the old
JPA entity creates the schema. Mutable maps keep the sample compatible with
XStream without opening JDK internals. No production connection URL is accepted.

Outputs are under:

```text
integration/common/liquibase/src/test/fixtures/axon4-token-generator/target/generated/
  tokens.mv.db
  tokens.sql
  README.txt
```

The generator refuses an existing database. Maven `clean` removes only this
standalone project's target output before recreating the synthetic data.

To inspect that **original database file**, rather than importing the bundled SQL,
run the reader in a separate Maven process:

```shell
./mvnw -pl integration/common/liquibase \
  -Dtest=Axon4TokenFixturePreflightTest \
  "-Dpolyflow.legacy-token-db=$PWD/integration/common/liquibase/src/test/fixtures/axon4-token-generator/target/generated/tokens" \
  test
```

Supply the base path without `.mv.db`. The reader uses H2 `IFEXISTS=TRUE` and
`ACCESS_MODE_DATA=r`: it will neither create a missing database nor open the file
for writes. The old writer must have exited first. This file example uses H2
2.3.232 on both sides; a different reader version may not support its file format.
The report is written to the same module target path as above.

To refresh the bundled regression fixture after intentionally changing the
producer, copy its `tokens.sql` to
`integration/common/liquibase/src/test/resources/fixtures/axon4/token-entry.sql`
and update the provenance README and expected report cases together.

## Other databases and limits

The fixture test is a controlled lab with fixed expected rows, not a generic
production database scanner. For another database, call the library API from an
application or a dedicated inspection harness using that database's JDBC driver:

```kotlin
import io.holunda.polyflow.liquibase.migration.TokenStorePreflight

readOnlyDataSource.connection.use { connection ->
  val report = TokenStorePreflight.inspect(connection)
  // Review tablePresent, maskColumnPresent and entries. No payloads are returned.
}
```

Provide a datasource with read-only credentials and any transaction required by
the driver for LOB reads. The API does not configure the datasource, change
transaction settings or close the supplied connection itself. Use a consistent
copy or stop processors for a stable segment inventory.

This sample exercises the old JPA token schema and serializer output. It does
**not** generate domain-event histories or Mongo `tracking-tokens` documents.
Replay and multi-source tokens are included to identify difficult cases. The
[opt-in JSON token upgrade](axon-framework-5-token-upgrade.md) now exercises mask
computation and native token reads for a restricted JSON subset. XML/Java
conversion, deployment-specific checksum histories and processor cutover remain
separate work. See [remaining migration work](axon-framework-5-open-items.md).
