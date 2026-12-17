# ADR 021: Native gateway smoke-test wiring

- Name: ADR-021
- Status: Accepted
- Date: 2026-12-16

## Context

The Spring Boot autoconfiguration and starter smoke tests still constructed `DefaultCommandGateway` with the removed Framework 4 builder. Both tests verify that engine-support configuration exposes data-entry and engine-task senders; they do not exercise command dispatch. Their test method parameters also need explicit Spring injection.

## Decision

Provide a Mockito-Kotlin `CommandGateway` mock in each test application instead of a real gateway wrapping a mocked command bus. Mark the sender test parameters with `@Autowired` so Spring resolves the actual configured sender beans.

Retain the real engine-support annotations, Camunda process application and sender-presence assertions. Keep production autoconfiguration unchanged. Native gateway dispatch, callback ordering and failure behavior remain covered by sender-module tests.

## Consequences

Both smoke tests use the Framework 5 gateway interface without adding unused gateway infrastructure. The autoconfiguration and starter remain tested through real Spring Boot contexts. No public API, configuration property, stored event, tracking token or upcaster changes are introduced.
