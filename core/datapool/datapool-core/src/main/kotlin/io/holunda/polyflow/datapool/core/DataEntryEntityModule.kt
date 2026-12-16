package io.holunda.polyflow.datapool.core

import io.holunda.polyflow.datapool.core.business.DataEntryAggregate
import io.holunda.polyflow.datapool.core.repository.FirstEventOnlyEventSourcingRepository
import org.axonframework.common.TypeReference
import org.axonframework.common.configuration.BaseModule
import org.axonframework.common.configuration.ComponentDefinition
import org.axonframework.common.configuration.Configuration
import org.axonframework.common.lifecycle.Phase
import org.axonframework.conversion.GeneralConverter
import org.axonframework.eventsourcing.EventSourcedEntityFactory
import org.axonframework.eventsourcing.EventSourcingRepository
import org.axonframework.eventsourcing.annotation.AnnotationBasedEventCriteriaResolver
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule
import org.axonframework.eventsourcing.eventstore.EventStore
import org.axonframework.eventsourcing.eventstore.TagResolver
import org.axonframework.eventsourcing.handler.InitializingEntityEvolver
import org.axonframework.eventsourcing.handler.SnapshottingEntityLifecycleHandler
import org.axonframework.eventsourcing.snapshot.api.SnapshotPolicy
import org.axonframework.eventsourcing.snapshot.store.SnapshotStore
import org.axonframework.messaging.commandhandling.CommandBus
import org.axonframework.messaging.commandhandling.CommandHandlingComponent
import org.axonframework.messaging.core.MessageTypeResolver
import org.axonframework.messaging.core.VersionedType
import org.axonframework.messaging.core.annotation.HandlerDefinition
import org.axonframework.messaging.core.annotation.ParameterResolverFactory
import org.axonframework.messaging.core.conversion.MessageConverter
import org.axonframework.messaging.eventhandling.conversion.EventConverter
import org.axonframework.modelling.StateManager
import org.axonframework.modelling.annotation.AnnotationBasedEntityIdResolverDefinition
import org.axonframework.modelling.entity.EntityCommandHandlingComponent
import org.axonframework.modelling.entity.annotation.AnnotatedEntityMetamodel

import java.util.function.BiConsumer

/**
 * Registers one repository for command routing and managed entity access.
 */
internal class DataEntryEntityModule(properties: DataPoolProperties) :
  BaseModule<DataEntryEntityModule>("DataEntryEntityModule"), EventSourcedEntityModule<String, DataEntryAggregate> {

  init {
    val firstOnly = properties.eventSourcingRepositoryType == FirstEventOnlyEventSourcingRepository::class.java.name
    require(firstOnly || properties.eventSourcingRepositoryType == EventSourcingRepository::class.java.name) {
      "Unsupported data-entry event-sourcing-repository-type: ${properties.eventSourcingRepositoryType}"
    }
    require(!firstOnly || properties.deletionStrategy != DeletionStrategyValue.strict) {
      "The first-event-only repository requires lax deletion: strict deletion needs the complete event history."
    }
    componentRegistry { registry ->
      registry.registerComponent(AnnotatedEntityMetamodel::class.java, entityName()) { buildModel(it) }
      registry.registerComponent(
        ComponentDefinition.ofTypeAndName(object : TypeReference<EventSourcingRepository<String, DataEntryAggregate>>() {}, entityName())
          .withBuilder { c -> repository(c, properties, firstOnly) }
          .onStart(Phase.LOCAL_MESSAGE_HANDLER_REGISTRATIONS, BiConsumer { c, repository ->
            c.getComponent(StateManager::class.java).register(repository)
          })
      )
      registry.registerComponent(
        ComponentDefinition.ofTypeAndName(CommandHandlingComponent::class.java, entityName())
          .withBuilder { c ->
            val model = model(c)
            EntityCommandHandlingComponent(
              repository(c), model,
              AnnotationBasedEntityIdResolverDefinition().createIdResolver(entityType(), idType(), model, c)
            )
          }
          .onStart(Phase.LOCAL_MESSAGE_HANDLER_REGISTRATIONS, BiConsumer { c, handler -> c.getComponent(CommandBus::class.java).subscribe(handler) })
      )
    }
  }

  override fun idType(): Class<String> = String::class.java
  override fun entityType(): Class<DataEntryAggregate> = DataEntryAggregate::class.java

  @Suppress("UNCHECKED_CAST")
  private fun model(c: Configuration): AnnotatedEntityMetamodel<DataEntryAggregate> =
    c.getComponent(AnnotatedEntityMetamodel::class.java, entityName()) as AnnotatedEntityMetamodel<DataEntryAggregate>

  private fun buildModel(c: Configuration): AnnotatedEntityMetamodel<DataEntryAggregate> = AnnotatedEntityMetamodel.forConcreteType(
    entityType(), c.getComponent(ParameterResolverFactory::class.java), c.getComponent(HandlerDefinition::class.java),
    c.getComponent(MessageTypeResolver::class.java), c.getComponent(MessageConverter::class.java), c.getComponent(EventConverter::class.java)
  )

  @Suppress("UNCHECKED_CAST")
  private fun repository(c: Configuration): EventSourcingRepository<String, DataEntryAggregate> =
    c.getComponent(EventSourcingRepository::class.java, entityName()) as EventSourcingRepository<String, DataEntryAggregate>

  private fun repository(c: Configuration, properties: DataPoolProperties, firstOnly: Boolean): EventSourcingRepository<String, DataEntryAggregate> {
    val store = c.getComponent(EventStore::class.java)
    val criteria = AnnotationBasedEventCriteriaResolver(entityType(), idType(), c)
    val tags = c.getComponent(TagResolver::class.java)
    val evolver = InitializingEntityEvolver(EventSourcedEntityFactory.fromNoArgument<String, DataEntryAggregate>(::DataEntryAggregate), model(c))
    if (firstOnly) return FirstEventOnlyEventSourcingRepository(entityType(), store, criteria, tags, evolver)
    val type = c.getComponent(MessageTypeResolver::class.java).resolveOrThrow(entityType())
    return EventSourcingRepository(idType(), entityType(), SnapshottingEntityLifecycleHandler(
      store, criteria, tags, evolver, SnapshotPolicy.afterEvents(properties.snapshotThreshold),
      VersionedType.of(type.qualifiedName(), type.version()), c.getComponent(GeneralConverter::class.java),
      entityType(), c.getComponent(SnapshotStore::class.java)
    ))
  }
}
