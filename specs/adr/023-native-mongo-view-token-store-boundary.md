# ADR 023: Native Mongo view processor and token-store boundary

- Name: ADR-023
- Status: Accepted
- Date: 2026-12-17

## Context

Mongo View still referenced removed Framework 4 processor and serializer APIs. Its Axon Mongo extension dependency was already commented out, so the template and token-store classes could not resolve. Framework 5.4.3 open source has no compatible Mongo token store. The documented native Mongo successor belongs to licensed Axoniq Framework 5.5+, outside the selected distribution/version.

The caller chose to retain Mongo projections and OSS Framework 5.4.3 while requiring an application-provided durable `TokenStore`.

## Decision

Remove the obsolete Axon Mongo template and token-store bean factories. Require an explicitly named `mongoViewTokenStore` bean, exposed by the application as `TokenStore`. Bind that store to an explicit native pooled-streaming processor and reject the known `InMemoryTokenStore` implementation. A generic default token store cannot silently satisfy this named dependency. The application remains responsible for ensuring its chosen implementation is durable.

Preserve the processor identifier `io.holunda.camunda.taskpool.view.mongo.service` and namespace-based handler selection. Port replay to native configuration-module lookup and compose shutdown, token reset and restart futures in order. Propagate failures, and bound the replay wait to 30 seconds. Keep reactive Mongo projection repositories and change tracking unchanged.

Remove legacy serializers/template references from test wiring. Test contexts provide a named token-store mock. Add the synchronous Mongo driver only to test scope for existing container cleanup helpers; production projections retain the reactive driver.

## Consequences

Applications must explicitly provide the durable store; startup cannot rely on the removed automatic Mongo store. Existing Mongo token documents are not read, moved, converted or deleted by this change. A deployment must separately establish compatible token positions or an intentional projection replay/rebuild plan before activating a different backing store. Keeping the processor name does not migrate token data between stores.

The former `indexes.token-store` setting is retained for binding compatibility but no longer creates Mongo token indexes. Index management belongs to the supplied store. Legacy collection-name constants remain available, but no Axon event, token, snapshot or saga collections are configured automatically.

Tests cover processor identity/handler selection, use of the exact supplied token store, rejection of in-memory tokens, ordered replay and reset-failure propagation. Database/container integration tests retain their existing profiles.

References: [Framework comparison](https://docs.axoniq.io/axon-framework-reference/5.4/framework-comparison/) and [Mongo module documentation](https://docs.axoniq.io/axon-framework-reference/development/mongo/).
