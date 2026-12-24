package io.holunda.polyflow.datapool.core.repository

import org.axonframework.eventsourcing.CriteriaResolver
import org.axonframework.eventsourcing.EventSourcingRepository
import org.axonframework.eventsourcing.eventstore.EventStore
import org.axonframework.eventsourcing.eventstore.SourcingCondition
import org.axonframework.eventsourcing.eventstore.TagResolver
import org.axonframework.eventsourcing.handler.EntityLifecycleHandler
import org.axonframework.eventsourcing.handler.InitializingEntityEvolver
import org.axonframework.eventsourcing.handler.SimpleEntityLifecycleHandler
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import java.util.concurrent.CompletableFuture

/**
 * Repository that reconstructs state from the first event without using snapshots.
 * The source is consumed completely so the event store retains its concurrency boundary.
 */
class FirstEventOnlyEventSourcingRepository<T : Any>(
  entityType: Class<T>,
  eventStore: EventStore,
  criteriaResolver: CriteriaResolver<String>,
  tagResolver: TagResolver,
  evolver: InitializingEntityEvolver<String, T>
) : EventSourcingRepository<String, T>(
  String::class.java,
  entityType,
  firstEventLifecycle(eventStore, criteriaResolver, tagResolver, evolver)
)

private fun <T : Any> firstEventLifecycle(
  eventStore: EventStore,
  criteriaResolver: CriteriaResolver<String>,
  tagResolver: TagResolver,
  evolver: InitializingEntityEvolver<String, T>
): EntityLifecycleHandler<String, T> {
  val delegate = SimpleEntityLifecycleHandler(eventStore, criteriaResolver, tagResolver, evolver)
  return object : EntityLifecycleHandler<String, T> by delegate {
    @Suppress("UNCHECKED_CAST")
    override fun source(identifier: String, context: ProcessingContext): CompletableFuture<T> = eventStore.transaction(context)
      .source(SourcingCondition.conditionFor(criteriaResolver.resolve(identifier, context)))
      .reduce<T>(null) { entity, entry -> entity ?: evolver.evolve(identifier, null, entry.message(), context) } as CompletableFuture<T>
  }
}
