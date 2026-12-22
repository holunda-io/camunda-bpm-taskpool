# ADR 028: Oracle provisioning readiness through JDBC

- Name: ADR-028
- Status: Accepted
- Date: 2026-12-22

## Context

Oracle XE provisioning reports ORA-12514 after Testcontainers sees the image's
ready log. Startup diagnostics show the database has services but the listener advertises
none. A named test database and a bounded JDBC wait still reproduce the failure.
Explicit loopback listener registration makes both provisioning tests pass.

## Decision

Create an explicitly named disposable pluggable test database. Retain the image's
normal startup wait, set its in-memory LOCAL_LISTENER address to TCP loopback
port 1521 and request registration through SQL*Plus. Check registration succeeds,
then poll a real JDBC connection with the container's
configured service and application credentials, bounded to two minutes. Do not
start Spring/Liquibase until that check succeeds. Retain container logs for
startup diagnosis and fail if JDBC readiness never arrives.

## Consequences

The existing Oracle core/view provisioning suites test the actual schema once
the service is usable. This does not skip Oracle, change production JDBC URLs,
relax schema validation or alter production data. Test startup may wait longer
than the image's early ready message.
