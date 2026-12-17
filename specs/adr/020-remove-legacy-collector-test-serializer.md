# ADR 020: Remove the legacy collector test serializer

- Name: ADR-020
- Status: Accepted
- Date: 2026-12-16

## Context

The collector property-context test still declared an XStream event serializer using Framework 4 APIs that are absent from Framework 5. This prevented test compilation even though collector property binding and its mocked senders do not use that serializer.

## Decision

Remove the unused serializer bean, its migration TODO and XStream/Serializer imports from `CamundaTaskpoolCollectorPropertiesExtendedTest`. Keep all three existing configuration scenarios, assertions and required sender/service mocks. Use Mockito-Kotlin consistently for the mock enricher.

Do not add an XStream dependency or an unused replacement converter. Production serialization and event conversion remain outside this test-only change.

## Consequences

Collector tests can compile against Framework 5 without legacy serializer APIs. Configuration defaults, explicitly changed properties and listener exclusion settings retain their existing automated coverage. No public API, configuration property, stored event, tracking token or upcaster is changed.
