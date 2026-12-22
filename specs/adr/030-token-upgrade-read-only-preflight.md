# ADR 030: Inspect existing tokens before designing their upgrade

- Name: ADR-030
- Status: Accepted
- Date: 2026-12-22

## Context

The caller approved existing-token upgrade work but does not know which deployed
token formats are present. They chose a read-only inspection/preflight first.
Schema-only changes do not establish serialized-token compatibility.

## Decision

Provide an explicitly invoked JDBC inspection API in the Liquibase module,
without startup registration. Use the caller's connection and database metadata
to locate the native TOKEN_ENTRY table and report MASK presence, processor/segment
identities, declared token types, owner-value presence and bounded payload-format
hints. Do not return or log token payloads. Treat unreadable or unfamiliar formats
as unknown, never as compatible.

Inspect bytes only; do not deserialize arbitrary legacy classes or XML. Separate
JSON/XML appearance from proven compatibility. Support ordinary binary and JDBC
LOB representations; report LOBs that cannot be read with the supplied connection
rather than changing transaction settings. The caller owns the connection,
transaction and read-only database credentials.

## Consequences

No schema or token row is changed, and no processor is reset. Inspection results
inform a later upgrade design; they do not authorize deployment or automatically
convert tokens. Inspect a quiesced backup/copy for a stable segment inventory.
Mask migration, XML conversion, replay/multi-source tokens and Liquibase checksum
handling remain separate decisions after examining the report.
