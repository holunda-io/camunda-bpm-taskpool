# ADR 024: Framework 5 token mask in fresh-install baselines

- Name: ADR-024
- Status: Superseded by [ADR-034](./034-opt-in-json-token-upgrade.md)
- Date: 2026-12-17

## Context

The JPA repository integration context fails Hibernate schema validation because
Framework 5's `TokenEntry` requires `MASK`, while the shared event-processing
baseline still provisions the Framework 4 token columns.

## Decision

Following ADR-003's baseline convention, declare `MASK` as a non-null integer
column in the existing fresh-install event-processing baselines for H2, MariaDB,
SQL Server, Oracle and PostgreSQL. Do not supply a default: the framework writes
the actual segment mask. Keep the shared core/view changeset identity so a
monolith provisions the table once. Verify the column through both deployment
masters and retain Hibernate validation in JPA repository tests.

This changes baseline DDL only. It does not upgrade previously provisioned
databases, rewrite token payloads or populate existing token rows. Existing
deployments require a separately planned schema/data migration and Liquibase
checksum handling before this baseline can be used. Do not clear checksums or
delete tokens automatically.

## Consequences

Fresh databases match the Framework 5 token entity. Historic token masks must
be computed from each processor's complete segment set; a blanket default is
incorrect for split processors. Stored token class-name compatibility also
requires assessment. Existing-deployment migration remains separate work.

See the [Framework 5 token-store migration guide](https://docs.axoniq.io/axon-framework-reference/5.4/migration/paths/token-store/).
