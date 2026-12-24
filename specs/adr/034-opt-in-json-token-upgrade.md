# ADR 034: Opt-in JSON token upgrade with preserved positions

- Name: ADR-034
- Status: Accepted
- Date: 2026-12-22

## Context

The caller approved moving from generated Axon 4 fixtures to token migration.
Framework 5 needs per-segment masks and compatible token metadata. Modifying the
old baseline to add MASK also changes checksums of already applied changesets.

## Decision

Restore the pre-MASK event baseline SQL and add one shared schema-evolution
changelog to both deployment masters. Fresh/empty schemas gain MASK there;
populated old stores must run a separate opt-in token-upgrade changelog first.
Do not clear checksums or rewrite old DATABASECHANGELOG rows.

Provide a read-only upgrade plan. Support absent tokens and strictly validated
JSON global, gap-aware and store-configuration tokens. Normalize their declared
type names to current Framework 5 names without changing payload bytes, positions,
gaps, processor names or segment IDs. Reject unknown fields/formats, replay,
merged and multi-source tokens, owner values, inconsistent masks and invalid
segment topologies. Do not silently skip incompatible processors.

The opt-in workflow requires an explicit processors-stopped acknowledgement,
validates the entire table before token DDL, adds nullable MASK, applies planned
mask/type updates transactionally, and finally enforces NOT NULL. A complete
processor segment set determines masks; unequal layouts are supported. Guard
updates against changes to timestamp, owner, type and prior mask. This does not
detect arbitrary out-of-band payload writes; a quiescent store is required.

## Consequences

Operators need a backup, stopped processors and released claims. JDBC/Liquibase
transaction handling owns commits; DDL may commit independently on some dialects.
A failed run may leave nullable MASK and must be inspected before retry. No
automatic rollback, token reset or event replay is supplied. Restore a verified
backup if rollback is needed before restarting the old application.

These changes are not included as an automatic populated-store upgrade. The
current development version remains unchanged; publication of schema evolution
requires a minor/major release according to [ADR-003](./003-liquibase-baseline-composition.md).
This supersedes [ADR-024](./024-framework-5-token-mask-baseline.md)'s placement of
MASK directly in the old baseline. Other historic baseline edits or adoption
histories still require deployment-specific verification.

Payload-column types are retained. The H2 Polyflow baseline's VARBINARY differs
from the native entity's BLOB expectation under strict Hibernate validation;
readability tests disable schema management and do not resolve that separate
schema-validation question. No silent payload-column conversion is added.
