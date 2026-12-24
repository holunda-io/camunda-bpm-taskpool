# ADR 012: Temporarily disable legacy upcasters

- Name: ADR-012
- Status: Accepted
- Date: 2026-12-15

## Context

The open-source Axon Framework 5.4.3 migration cannot compile the existing
upcasters because their Framework 4 APIs were removed. The migration and its
Spring Boot 4.2.0 upgrade have been committed as an incomplete checkpoint.
The caller requested temporarily commenting out the upcasters so other
migration work can continue.

## Decision

Temporarily comment out Taskpool and Datapool upcaster implementations, chain
factory functions, helper declarations, and their associated tests. Preserve
their full source and assertions in place with an explicit restoration marker.
Comment out the Datapool upcaster import and Spring `@Import` registration.
Do not introduce no-op replacement APIs, commercial dependencies or Maven
source/test exclusions.

This temporarily supersedes the requirement in [ADR-011](./011-axon-framework-5-migration.md)
to retain active historic-event transformations. The transformations must be
restored through a verified open-source compatibility implementation before
relying on replay of historic events.

## Consequences

Current-version events can be compiled and tested independently of the removed
upcaster APIs. The commented upcaster tests are not compiled or executed and
must not be counted as passing. The upcaster-chain factory functions and
upcaster classes are unavailable to consumers while commented out.

Historic event type renames, XML repairs and missing-field transformations are
unavailable. The migration checkpoint is not suitable for deployment against
historic event stores. Stored events and tracking tokens remain untouched.
Other Framework 5 and Spring Boot 4 migration errors remain separate work.
