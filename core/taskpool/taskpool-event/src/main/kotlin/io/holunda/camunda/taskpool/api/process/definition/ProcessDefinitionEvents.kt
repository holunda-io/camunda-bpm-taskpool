package io.holunda.camunda.taskpool.api.process.definition

import org.axonframework.eventsourcing.annotation.EventTag
import org.axonframework.messaging.eventhandling.annotation.Event
import org.camunda.bpm.engine.variable.VariableMap
import org.camunda.bpm.engine.variable.Variables

/**
 * Event sent after a new process has been deployed.
 */
@Event(version = "2")
data class ProcessDefinitionRegisteredEvent(
  @EventTag(key = "ProcessDefinitionAggregate")
  val processDefinitionId: String,
  val processDefinitionKey: String,
  val processDefinitionVersion: Int,
  val applicationName: String,
  val processName: String,
  val processVersionTag: String?,
  val processDescription: String?,
  val formKey: String?,
  val startableFromTasklist: Boolean,
  val candidateStarterUsers: Set<String> = setOf(),
  val candidateStarterGroups: Set<String> = setOf(),
  val payload: VariableMap = Variables.createVariables(),
)

/**
 * Event emitted when a process definition becomes suspended.
 */
@Event(version = "2")
data class ProcessDefinitionSuspendedEvent(
  @EventTag(key = "ProcessDefinitionAggregate")
  val processDefinitionId: String,
  val payload: VariableMap = Variables.createVariables(),
)

/**
 * Event emitted when a process definition becomes active.
 */
@Event(version = "2")
data class ProcessDefinitionActivatedEvent(
  @EventTag(key = "ProcessDefinitionAggregate")
  val processDefinitionId: String,
  val payload: VariableMap = Variables.createVariables(),
)

/**
 * Event emitted when a process definition is unregistered after it was removed from Camunda.
 */
@Event(version = "2")
data class ProcessDefinitionUnregisteredEvent(
  @EventTag(key = "ProcessDefinitionAggregate")
  val processDefinitionId: String,
  val payload: VariableMap = Variables.createVariables(),
)
