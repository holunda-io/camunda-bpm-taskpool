# ADR 013: Kotlin entity annotation class literals

- Name: ADR-013
- Status: Accepted
- Date: 2026-12-15

## Context

The Framework 5 migration emitted `idType = String::class.java` in the four
Kotlin aggregate stereotypes. Kotlin kapt fails to generate annotation stubs
with `Unsupported compile-time value CALL ... <get-java>` for these expressions.

## Decision

Use the Kotlin class literal `idType = String::class` in `@EventSourced`
annotations. Retain explicit identifier types and existing tag keys as specified
in [ADR-011](./011-axon-framework-5-migration.md). Java API calls that expect a
`Class`, such as repository builders, continue to use `String::class.java`
where appropriate.

## Consequences

Kapt can encode the identifier class in annotation metadata. Aggregate identity,
event tags and runtime behavior remain unchanged. Compiler validation covers
this syntax requirement; no runtime test for a type-system guarantee is needed.
Remaining Framework 5 repository and handler API errors are separate migration
work.
