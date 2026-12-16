# ADR 014: Remove legacy engine-client test wiring

- Name: ADR-014
- Status: Accepted
- Date: 2026-12-15

## Context

The engine-client property context test still declares an XStream event
serializer and orders its mock configuration before Axon metrics configuration.
The Framework 5 dependencies no longer supply these Framework 4 APIs, preventing
test compilation.

## Decision

Remove the unused serializer bean, XStream imports and metrics ordering from
`CamundaEngineClientPropertiesExtendedTest`. Retain its service mocks and all
property assertions. Do not introduce a replacement converter merely to bind
engine-client configuration properties.

Remove the redundant `EventSink` mock as well: Framework 5 registers its
`EventStore` as an event sink, so the additional mock makes `EventGateway`
configuration ambiguous.

Provide an in-memory token store for the Framework 5 streaming processor that
starts in this context. This keeps the property tests independent of database
setup while retaining real context initialization.

## Consequences

The property test no longer depends on removed serializer or metrics APIs.
Production event conversion is unchanged. The existing default-application-name
and explicitly configured application-name tests verify the context behavior.
