package io.holunda.polyflow.datapool.core.business

import io.holunda.camunda.taskpool.api.business.CreateDataEntryCommand
import io.holunda.camunda.taskpool.api.business.CreateOrUpdateDataEntryCommand
import io.holunda.camunda.taskpool.api.business.UpdateDataEntryCommand
import io.holunda.camunda.taskpool.api.business.createdEvent
import io.holunda.polyflow.datapool.core.DeletionStrategy
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.eventhandling.gateway.EventAppender
import org.axonframework.modelling.StateManager
import org.axonframework.modelling.repository.Repository
import org.springframework.stereotype.Component
import java.util.concurrent.CompletableFuture

/**
 * Handler that creates a data entry once and updates existing entries.
 */
@Component
class CreateOrUpdateCommandHandler(
  private val stateManager: StateManager,
  private val deletionStrategy: DeletionStrategy
) {
  /**
   * Loads or initializes the entity within the current processing context.
   */
  @CommandHandler
  fun createOrUpdate(
    command: CreateOrUpdateDataEntryCommand,
    context: ProcessingContext,
    eventAppender: EventAppender
  ): CompletableFuture<Void> {
    val repository = stateManager.repository(DataEntryAggregate::class.java, String::class.java)
      as Repository.LifecycleManagement<String, DataEntryAggregate>
    return repository.loadOrCreate(command.dataIdentity, context).thenAccept { managed ->
      val entity = managed.entity()
      if (entity?.hasCreationEvent() == true) {
        entity.handle(UpdateDataEntryCommand(command.dataEntryChange), deletionStrategy, eventAppender)
      } else {
        eventAppender.append(CreateDataEntryCommand(command.dataEntryChange).createdEvent())
      }
    }
  }
}
