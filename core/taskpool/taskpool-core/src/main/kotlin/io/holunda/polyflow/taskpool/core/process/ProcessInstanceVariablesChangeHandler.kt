package io.holunda.polyflow.taskpool.core.process

import io.holunda.camunda.taskpool.api.process.variable.ChangeProcessVariablesForExecutionCommand
import org.axonframework.modelling.StateManager
import org.axonframework.modelling.repository.Repository
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.eventhandling.gateway.EventAppender
import java.util.concurrent.CompletableFuture
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.springframework.stereotype.Component

/**
 * This handler makes sure that an update of variables can be sent without a create of the process instance.
 */
@Component
class ProcessInstanceVariablesChangeHandler(
  private val stateManager: StateManager
) {

  /**
   * Update variables on existing instance aggregate or create a new one, if missed.
   */
  @CommandHandler
  fun update(command: ChangeProcessVariablesForExecutionCommand, context: ProcessingContext, eventAppender: EventAppender): CompletableFuture<Void> {
    val repository = stateManager.repository(ProcessInstanceAggregate::class.java, String::class.java)
      as Repository.LifecycleManagement<String, ProcessInstanceAggregate>
    return repository.loadOrCreate(command.sourceReference.instanceId, context)
      .thenAccept { (it.entity() ?: ProcessInstanceAggregate()).changeVariables(command, eventAppender) }
  }

}
