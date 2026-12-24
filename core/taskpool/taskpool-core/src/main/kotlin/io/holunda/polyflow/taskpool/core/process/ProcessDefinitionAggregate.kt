package io.holunda.polyflow.taskpool.core.process

import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent
import io.holunda.camunda.taskpool.api.process.definition.SuspendProcessDefinitionCommand
import io.holunda.camunda.taskpool.api.process.definition.ActivateProcessDefinitionCommand
import io.holunda.camunda.taskpool.api.process.definition.UnregisterProcessDefinitionCommand
import io.holunda.camunda.taskpool.mapper.process.suspendEvent
import io.holunda.camunda.taskpool.mapper.process.activateEvent
import io.holunda.camunda.taskpool.mapper.process.unregisterEvent
import io.holunda.camunda.taskpool.api.process.definition.RegisterProcessDefinitionCommand
import io.holunda.camunda.taskpool.mapper.process.registerEvent
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator
import org.axonframework.eventsourcing.annotation.EventSourcingHandler
import org.axonframework.extension.spring.stereotype.EventSourced
import org.axonframework.messaging.eventhandling.gateway.EventAppender

/**
 * Command model responsible for commands on process definition.
 */
@EventSourced(tagKey = "ProcessDefinitionAggregate", idType = String::class)
class ProcessDefinitionAggregate @EntityCreator constructor() {

  lateinit var processDefinitionId: String

  /**
   * Handles registration, no [CommandHandler] annotation, since we use an external handler.
   * @param command registration command.
   */
  fun handle(command: RegisterProcessDefinitionCommand, eventAppender: EventAppender) {
    eventAppender.append(command.registerEvent())
  }

  /**
   * Applies the lifecycle event for a suspended definition.
   */
  fun handle(command: SuspendProcessDefinitionCommand, eventAppender: EventAppender) {
    eventAppender.append(command.suspendEvent())
  }

  /**
   * Applies the lifecycle event for an activated definition.
   */
  fun handle(command: ActivateProcessDefinitionCommand, eventAppender: EventAppender) {
    eventAppender.append(command.activateEvent())
  }

  /**
   * Applies the lifecycle event for an unregistered definition.
   */
  fun handle(command: UnregisterProcessDefinitionCommand, eventAppender: EventAppender) {
    eventAppender.append(command.unregisterEvent())
  }

  /**
   * React on registration of a new process definition.
   */
  @EventSourcingHandler
  fun on(event: ProcessDefinitionRegisteredEvent) {
    this.processDefinitionId = event.processDefinitionId
  }
}
