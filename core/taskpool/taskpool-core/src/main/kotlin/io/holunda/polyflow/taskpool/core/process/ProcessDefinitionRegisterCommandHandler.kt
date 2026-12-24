package io.holunda.polyflow.taskpool.core.process

import io.holunda.camunda.taskpool.api.process.definition.RegisterProcessDefinitionCommand
import io.holunda.camunda.taskpool.api.process.definition.SuspendProcessDefinitionCommand
import io.holunda.camunda.taskpool.api.process.definition.ActivateProcessDefinitionCommand
import io.holunda.camunda.taskpool.api.process.definition.UnregisterProcessDefinitionCommand
import org.axonframework.modelling.StateManager
import org.axonframework.modelling.repository.Repository
import org.axonframework.modelling.repository.EntityNotFoundException
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.eventhandling.gateway.EventAppender
import java.util.concurrent.CompletableFuture
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.springframework.stereotype.Component

/**
 * Handler allowing to register existing definition multiple times.
 */
@Component
class ProcessDefinitionRegisterCommandHandler(
  private val stateManager: StateManager
) {

  /**
   * Submits a register definition command to an existing aggregate or a new aggregate.
   */
  @CommandHandler
  fun register(command: RegisterProcessDefinitionCommand, context: ProcessingContext, eventAppender: EventAppender): CompletableFuture<Void> {
    val repository = stateManager.repository(ProcessDefinitionAggregate::class.java, String::class.java)
      as Repository.LifecycleManagement<String, ProcessDefinitionAggregate>
    return repository.loadOrCreate(command.processDefinitionId, context)
      .thenAccept { (it.entity() ?: ProcessDefinitionAggregate()).handle(command, eventAppender) }
  }

  /**
   * Submits a suspension command to its definition aggregate.
   */
  @CommandHandler
  fun suspend(command: SuspendProcessDefinitionCommand, context: ProcessingContext, eventAppender: EventAppender): CompletableFuture<Void> =
    withDefinition(command.processDefinitionId, context) { it.handle(command, eventAppender) }

  /**
   * Submits an activation command to its definition aggregate.
   */
  @CommandHandler
  fun activate(command: ActivateProcessDefinitionCommand, context: ProcessingContext, eventAppender: EventAppender): CompletableFuture<Void> =
    withDefinition(command.processDefinitionId, context) { it.handle(command, eventAppender) }

  /**
   * Submits an unregistration command to its definition aggregate.
   */
  @CommandHandler
  fun unregister(command: UnregisterProcessDefinitionCommand, context: ProcessingContext, eventAppender: EventAppender): CompletableFuture<Void> =
    withDefinition(command.processDefinitionId, context) { it.handle(command, eventAppender) }
  private fun withDefinition(id: String, context: ProcessingContext, handler: (ProcessDefinitionAggregate) -> Unit): CompletableFuture<Void> =
    requireNotNull(stateManager.repository(ProcessDefinitionAggregate::class.java, String::class.java)).load(id, context)
      .thenAccept { handler(it.entity() ?: throw EntityNotFoundException(id)) }
}
