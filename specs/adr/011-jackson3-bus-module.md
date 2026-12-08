# ADR 011: Jackson 3 bus serialization module

- Name: ADR-011
- Status: Accepted
- Date: 2026-12-08

## Context

`polyflow-bus-jackson` configures Jackson 2 for Polyflow messages and payloads.
Applications adopting Jackson 3 need equivalent type mappings and polymorphic
metadata. Jackson 3 uses `tools.jackson` packages and immutable mappers configured
through builders, so the existing Jackson 2 configuration cannot be reused directly.

## Decision

Add `core/bus-jackson3`, published as `polyflow-bus-jackson3`, alongside the existing
Jackson 2 module. Use the `io.holunda.polyflow.bus.jackson3` package and manage its
Jackson dependencies with a module-local Jackson 3 BOM, using `jackson3.version`.
Keep Jackson and Spring dependencies provided, as in the Jackson 2 module.

Provide a builder extension and Java helper that register the same abstract type
mappings for Camunda `VariableMap` and `DataEntryState`, plus `@class` mix-ins for
`SourceReference`, `AuthorizationChange`, `Criterion`, and `ProcessVariableFilter`.
Retain the shared `com.fasterxml.jackson.annotation` annotations used by Jackson 3.
Applications register Kotlin support before building the mapper.

Register a Spring fallback mapper with the `payloadObjectMapper` qualifier,
conditional on the absence of a qualified Jackson 3 mapper. Use a distinct bean
method name so the Jackson 2 and Jackson 3 fallback mappers can coexist.

## Consequences

Applications can adopt Jackson 3 explicitly without changing existing Jackson 2
integrations. The new module does not migrate Axon serializers or existing Spring
injection points that expect a Jackson 2 `ObjectMapper`.

Callers configure a builder and call `build()` instead of mutating an existing
mapper. The fallback discovers Jackson 3 modules and supplies Kotlin support.
Both modules require matching serialization coverage as the domain model evolves.
Compatibility tests cover representative polymorphic JSON across both versions;
applications remain responsible for their own custom payload types and serializers.
