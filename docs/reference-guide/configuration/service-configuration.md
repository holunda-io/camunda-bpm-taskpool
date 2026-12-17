# Service Configuration

## Axon service flow

Polyflow services communicate through Axon Framework. A collector converts an
incoming process-engine trigger into an Axon command and sends it through the
command bus to the core service. The core service loads its event-sourced
aggregates, applies events, and publishes them through the event bus. A view
service consumes that stream with tracking event processors and updates its
projections.

This flow determines each service's runtime configuration. It is separate from
the Liquibase configuration, which only provisions the database objects needed
by the selected service. See [Persistence configuration](persistence.md) for
the master changelog selected by each deployment topology.

## Core service

The core service owns Polyflow aggregates and command handling. It needs an
Axon event store so aggregates can be loaded from their event history:

- With Axon Server, configure the Axon Server connection and use its event
  store.
- Without Axon Server, configure a durable relational Axon event store. The
  core Liquibase master provisions `DOMAIN_EVENT_ENTRY` and
  `SNAPSHOT_EVENT_ENTRY` for this purpose.

The core service also handles events and needs token storage. The core master
includes `TOKEN_ENTRY` and retains `DEAD_LETTER_ENTRY`; active dead-letter
queueing requires a separately supported runtime implementation, as described below.

## View service

An independently deployed view service is an event-tracking consumer. It does
not load event-sourced aggregates and does not own the event store. Its durable
state is its projections and the tracking token that identifies its event-stream position.
Dead-letter persistence depends on a separately supported queue implementation.

Configure the independent view application with an in-memory Axon event store.
Expose the storage engine through its interface so native decorators can wrap it.
This project uses no sagas and needs no saga-store bean. The view Liquibase master
continues to provide the projection, token and retained dead-letter objects.

```kotlin
import io.holunda.polyflow.view.jpa.EnablePolyflowJpaView
import org.axonframework.eventsourcing.eventstore.inmemory.InMemoryEventStorageEngine
import org.axonframework.eventsourcing.eventstore.EventStorageEngine
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ViewAxonConfiguration {

  @Bean
  fun eventStorageEngine(): EventStorageEngine = InMemoryEventStorageEngine()
}

@SpringBootApplication
@EnablePolyflowJpaView
class ViewApplication
```

`@EnablePolyflowJpaView` is required for a JPA view service. It imports the
Polyflow view configuration, including the JPA entity scan for projection
entities and Axon's `TokenEntry` entity. Do not rely on
the application's `@SpringBootApplication` package scan to discover them: the
application package commonly does not contain the Polyflow entity packages.

Do not use this configuration in a monolith where the core and view share the
same Axon configuration: that service needs the core's durable or Axon Server
event store.

## Event processing and sagas

Both core and view services process events and require token storage. The existing
Liquibase masters also retain `DEAD_LETTER_ENTRY`, but this table alone does not
activate a queue. The selected open-source Framework 5.4.3 dependencies do not
provide the former `DeadLetterEntry` entity. The documented DLQ implementation
belongs to the separate Axoniq module; see the [module catalog](https://docs.axoniq.io/axon-framework-reference/5.4/modules/).
Polyflow does not configure a DLQ in this setup. Existing dead-letter rows and
schemas remain untouched; using or replaying them requires a separate compatible
queue implementation and migration assessment.

The Polyflow core and view masters do not provision optional saga tables.
No saga runtime is configured by this project.
