# ADR 035: Verify the legacy storage boundary before restoring upcasters

- Name: ADR-035
- Status: Accepted
- Date: 2026-12-23

## Context

Historic-event restoration follows the token upgrade. The routing spike in
[ADR-031](./031-historic-event-routing-feasibility.md) starts from constructed
messages, so it does not establish that the native JPA engine reads the retained
Framework 4 database schema.

## Decision

Add an executable boundary regression using the actual H2 core baseline, a
synthetic stored row with null PAYLOAD_REVISION, a real Hibernate EntityManager
and the unmodified Framework 5.4.3 AggregateBasedJpaEventStorageEngine.

The baseline creates DOMAIN_EVENT_ENTRY with PAYLOAD_TYPE, PAYLOAD_REVISION,
EVENT_IDENTIFIER, META_DATA, TIME_STAMP and SEQUENCE_NUMBER. The native entity
instead queries AggregateEventEntry and its own property/column names. Without
explicit mapping, sourcing fails before the event converter runs. Spring naming
conventions alone cannot reconcile these different table and column names.
Application-provided storage engines or mappings need their own verification;
this result is about the default native engine against the retained baseline.

Also verify EventTypeResolver.DEFAULT: null and empty stored revisions map to
0.0.0, while explicit versions pass through unchanged. Do not equate missing
revisions with the earlier spike's artificial version 0. This resolver contract
test does not prove a successful database read of null revisions.

Before shipping a production transformation boundary, establish a compatible
legacy storage mapping or reader adapter without rewriting historic rows. Prove
aggregate sourcing and streaming, metadata, positions, tags/consistency markers
and append concurrency on the same legacy schema. Then retain original type and
version through pre-routing transformations and exercise all historic fixtures.

## Consequences

The new tests document a compatibility blocker, rather than restoring historic
reads. Existing upcasters stay disabled. No production storage mapping, schema
change, event rewrite, type alias or converter workaround is activated.

Fresh projection tests and in-memory aggregate tests cannot establish compatibility
with the producer's persisted event store. The previous green full reactor remains
valid within its test scope, not as evidence of historic aggregate replay.

The opt-in mapping follow-up is specified in
[ADR-036](./036-opt-in-legacy-event-jpa-mapping.md). The negative baseline test
continues to cover the default engine without that mapping.
