# ADR 036: Opt-in JPA mapping for legacy aggregate event tables

- Name: ADR-036
- Status: Accepted
- Date: 2026-12-23

## Context

[ADR-035](./035-legacy-event-storage-boundary.md) establishes that the native JPA
engine's default entity mapping does not read the retained Framework 4 tables.
The caller approved implementing the compatible storage boundary.

## Decision

Provide explicitly selected Jakarta Persistence XML mappings in polyflow-liquibase
for AggregateEventEntry against DOMAIN_EVENT_ENTRY. Do not auto-discover them as
META-INF/orm.xml and do not rewrite historic rows or baseline DDL. Each supported
database gets a mapping matching its retained physical layout, payload storage
and identifier generation: MariaDB identity, otherwise DOMAIN_EVENT_ENTRY_SEQ
with allocation size 50. H2 uses binary columns; the other dialects retain LOB
semantics. Preserve nullable legacy revisions.

Applications select one mapping resource for their persistence unit and retain
the native Framework 5.4.3 JPA event engine. They must verify existing sequence
state and allocation conventions against their actual old writer. Do not reset
sequences or enable Hibernate schema updates during cutover. The supplied mappings
target Polyflow's baselines, not arbitrary/custom Axon database schemas.

Verify sourcing, streaming/resume, event headers, raw payloads, aggregate tags,
consistency markers, appending after an old row and rejection of a stale append
against the retained schemas. A storage mapping does not rename historic events,
transform payloads, decode old XML or restore snapshots. Upcasters stay disabled
until their independent transformation and replay contracts are established.

## Consequences

The mapping is opt-in and does not change application storage selection. Hibernate
entity mappings replace annotations for this native entity, so they are tied to
the selected Framework version and need regression tests on future upgrades.
Snapshots and unrelated entities are unaffected. The retained required aggregate
columns also exclude untagged appends; these mappings target singly tagged
aggregate events. Store identifiers and token
positions must remain compatible; deployments still need a rehearsed cutover.
