# ADR 027: Default JPA tokens for Mongo projections

- Name: ADR-027
- Status: Accepted
- Date: 2026-12-22

## Context

The caller approved the staged follow-up work and chose a default JPA token
store for Mongo projections, overridable by an application-supplied store.
OSS Framework 5.4.3 remains the target; Mongo projection storage stays unchanged.

## Decision

Supersede the application-must-supply requirement in
[ADR-023](./023-native-mongo-view-token-store-boundary.md). Provide a JPA-backed
`mongoViewTokenStore` by default, backing off when an application supplies that
named bean. The Mongo default is not an unqualified default candidate, so it
does not suppress a general token store for other processors. An application can supply a compatible licensed Mongo token store
without adding licensed dependencies to Polyflow.

Require actual JPA infrastructure and a provisioned token schema for the default;
never silently fall back to in-memory tokens. Keep the existing processor name
and bind it to the selected named store. Custom implementations own their indexes
and durability. Test default selection, custom-store override, processor binding
and persistence across store instances.

## Consequences

The default adds relational token persistence alongside Mongo projections.
Applications using a custom token store should not have to configure a database
solely for the unused default. Existing Mongo token documents are not migrated
by choosing this default: cutover still needs an explicit token-position migration
or assessed replay plan. Projection and relational token writes do not acquire a
shared distributed transaction through this configuration.

Implement in the agreed order: establish the reactor baseline, implement the
existing-JPA-token upgrade, then introduce the Mongo default and its tests.
