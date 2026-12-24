# ADR 033: Generate token fixtures using an isolated Axon 4 writer

- Name: ADR-033
- Status: Accepted
- Date: 2026-12-22

## Context

The caller lacks production data and asked how to exercise preflight with data
created by an old version. Hand-authored prefix tests establish detection behavior
but do not demonstrate the schema and bytes written by an actual Axon 4 store.

## Decision

Provide a standalone Maven fixture generator under the Liquibase test directory,
without inheriting from or joining the Framework 5 reactor. Pin Axon 4.13.2 and
its serializer dependencies. Use its JpaTokenStore and TokenEntry entity with
Hibernate underscore naming to create a fresh local H2 database and SQL export.
Refuse to overwrite an existing database; regenerate with Maven clean.

Generate JSON, XStream XML and Java-serialized global, gap-aware, replay,
multi-source, absent and owned tokens. Include one-, three- and four-segment
processor layouts and no MASK column. Fix token timestamps and use only synthetic
values. Do not require opening JDK internals for XStream.

Check in the SQL export for an ordinary regression test. The test imports it into
an isolated database and inspects using a SELECT-only user. An optional H2 file
path instead inspects the generator's original database with IFEXISTS and
ACCESS_MODE_DATA=r. Assert that the old store class is absent from the reader's
classpath. Write a payload-free report under the module target directory.

## Consequences

Developers can reproduce and inspect real old token rows without production
access, mixing Framework versions or adding runtime dependencies. The regular
fixture test does not need to launch the old writer. The generator is invoked
separately, and its database/output remain under ignored target directories.

Synthetic cases are not a production inventory or a completed upgrade. The sample
contains special token types needing separate assessment; Java serialization is
reported UNKNOWN. It does not generate historic domain events or Mongo token
collections, validate replay compatibility, or migrate/reset token positions.
