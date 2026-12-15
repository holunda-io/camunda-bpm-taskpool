package io.holunda.camunda.taskpool.api.process.variable

import io.holunda.camunda.taskpool.api.task.SourceReference
import org.axonframework.messaging.commandhandling.annotation.Command
import org.axonframework.modelling.annotation.TargetEntityId

/**
 * Represents a change of process variables of a given process execution.
 */
@Command(routingKey = "processInstanceId")
data class ChangeProcessVariablesForExecutionCommand(
  val sourceReference: SourceReference,
  val variableChanges: List<ProcessVariableChange>
) {
  @TargetEntityId
  val processInstanceId: String = sourceReference.instanceId
}

/**
 * Variable change.
 */
interface ProcessVariableChange {
  val variableName: String
  val variableInstanceId: String
  val revision: Int
  val scopeActivityInstanceId: String
}

/**
 * Change exposing the creating of variable.
 */
data class ProcessVariableCreate(
  override val variableInstanceId: String,
  override val variableName: String,
  override val revision: Int,
  override val scopeActivityInstanceId: String,
  val value: ProcessVariableValue,
) : ProcessVariableChange

/**
 * Change exposing the updating of the variable.
 */
data class ProcessVariableUpdate(
  override val variableInstanceId: String,
  override val variableName: String,
  override val revision: Int,
  override val scopeActivityInstanceId: String,
  val value: ProcessVariableValue,
) : ProcessVariableChange

/**
 * Change exposing the deleting of variable.
 */
data class ProcessVariableDelete(
  override val variableInstanceId: String,
  override val variableName: String,
  override val revision: Int,
  override val scopeActivityInstanceId: String
) : ProcessVariableChange
