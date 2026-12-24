package io.holunda.polyflow.taskpool.core.task

import io.holunda.camunda.taskpool.api.task.CreateTaskCommand
import org.axonframework.modelling.StateManager
import org.axonframework.modelling.repository.Repository
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.eventhandling.gateway.EventAppender
import java.util.concurrent.CompletableFuture
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.axonframework.messaging.core.Metadata
import org.springframework.stereotype.Component

/**
 * Handler allowing to re-submit a create command for already existing task.
 */
@Component
class ExternalCommandHandler(
  private val stateManager: StateManager
) {

  /**
   * Create a new aggregate (default) or load existing and replay the creation command if already there.
   */
  @CommandHandler
  fun create(command: CreateTaskCommand, metadata: Metadata, context: ProcessingContext, eventAppender: EventAppender): CompletableFuture<Void> {
    val repository = stateManager.repository(TaskAggregate::class.java, String::class.java) as Repository.LifecycleManagement<String, TaskAggregate>
    return repository.loadOrCreate(command.id, context)
      .thenAccept { (it.entity() ?: TaskAggregate()).handle(command, metadata, eventAppender) }
  }
}
