package io.holunda.polyflow.taskpool.core.process

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.camunda.taskpool.api.process.instance.*
import io.holunda.camunda.taskpool.api.process.variable.ChangeProcessVariablesForExecutionCommand
import io.holunda.camunda.taskpool.api.process.variable.ProcessVariablesChangedEvent
import io.holunda.camunda.taskpool.mapper.process.*
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator
import org.axonframework.eventsourcing.annotation.EventSourcingHandler
import org.axonframework.extension.spring.stereotype.EventSourced
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.axonframework.messaging.eventhandling.gateway.EventAppender

/**
 * Aggregate representing the process instance.
 */
@EventSourced(tagKey = "ProcessInstanceAggregate", idType = String::class)
class ProcessInstanceAggregate @EntityCreator constructor() {

  lateinit var processInstanceId: String

  /**
   * Factory commands for process instances.
   */
  companion object {
    /**
     * Records process creation and returns the instance identifier.
     */
    @JvmStatic
    @CommandHandler
    fun start(cmd: StartProcessInstanceCommand, eventAppender: EventAppender): String {
      logger.debug { "Process instance started ${cmd.processInstanceId}, application: ${cmd.sourceReference.applicationName}." }
      eventAppender.append(cmd.startedEvent())
      return cmd.processInstanceId
    }
  }

  /**
   * Finish instance handler.
   */
  @CommandHandler
  fun finish(cmd: FinishProcessInstanceCommand, eventAppender: EventAppender) {
    logger.debug { "Process instance finished ${cmd.processInstanceId}, application: ${cmd.sourceReference.applicationName}." }
    eventAppender.append(cmd.finishedEvent())
  }

  /**
   * Cancel instance handler (by user).
   */
  @CommandHandler
  fun cancel(cmd: CancelProcessInstanceCommand, eventAppender: EventAppender) {
    logger.debug { "Process instance cancelled ${cmd.processInstanceId}, application: ${cmd.sourceReference.applicationName}." }
    eventAppender.append(cmd.cancelledEvent())
  }

  /**
   * Suspend instance handler (by user).
   */
  @CommandHandler
  fun suspend(cmd: SuspendProcessInstanceCommand, eventAppender: EventAppender) {
    logger.debug { "Process instance suspended ${cmd.processInstanceId}, application: ${cmd.sourceReference.applicationName}." }
    eventAppender.append(cmd.suspendedEvent())
  }

  /**
   * Resume instance handler (by user).
   */
  @CommandHandler
  fun resume(cmd: ResumeProcessInstanceCommand, eventAppender: EventAppender) {
    logger.debug { "Process instance resumed ${cmd.processInstanceId}, application: ${cmd.sourceReference.applicationName}." }
    eventAppender.append(cmd.resumedEvent())
  }


  /**
   * Process variables of an execution of this process instance has changed.
   *
   * No [CommandHandler] annotation, see [ProcessInstanceVariablesChangeHandler].
   */
  fun changeVariables(cmd: ChangeProcessVariablesForExecutionCommand, eventAppender: EventAppender) {
    logger.debug {
      "Variables: [${
        cmd.variableChanges.joinToString(",") { it.variableName }
      }] changed for process instance ${cmd.processInstanceId}, application: ${cmd.sourceReference.applicationName}."
    }
    eventAppender.append(cmd.toVariablesChangedEvent())
  }

  /**
   * Set process instance id.
   */
  @EventSourcingHandler
  fun on(event: ProcessInstanceStartedEvent) {
    this.processInstanceId = event.processInstanceId
  }

  /**
   * Set process instance id on variable change, if we missed the instance creation.
   */
  @EventSourcingHandler
  fun on(event: ProcessVariablesChangedEvent) {
    if (!this::processInstanceId.isInitialized) {
      this.processInstanceId = event.sourceReference.instanceId
    }
  }
}

private val logger = KotlinLogging.logger {}
