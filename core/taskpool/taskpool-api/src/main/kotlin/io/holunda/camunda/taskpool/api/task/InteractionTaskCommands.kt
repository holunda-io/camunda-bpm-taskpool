package io.holunda.camunda.taskpool.api.task

import org.axonframework.messaging.commandhandling.annotation.Command
import org.axonframework.modelling.annotation.TargetEntityId
import org.camunda.bpm.engine.variable.VariableMap
import java.util.*

/**
 * Assign a user to the task.
 */
@Command(routingKey = "id")
data class ClaimInteractionTaskCommand(
  @TargetEntityId
  override val id: String,
  override val sourceReference: SourceReference,
  override val taskDefinitionKey: String,
  val assignee: String
) : InteractionTaskCommand

/**
 * Un-assign a user from the task.
 */
@Command(routingKey = "id")
data class UnclaimInteractionTaskCommand(
  @TargetEntityId
  override val id: String,
  override val sourceReference: SourceReference,
  override val taskDefinitionKey: String
) : InteractionTaskCommand

/**
 * Complete a task using provided payload and an optional user (as assignee).
 */
@Command(routingKey = "id")
data class CompleteInteractionTaskCommand(
  @TargetEntityId
  override val id: String,
  override val sourceReference: SourceReference,
  override val taskDefinitionKey: String,
  val payload: VariableMap,
  val assignee: String?
): InteractionTaskCommand

/**
 * Set follow-up date for the task.
 */
@Command(routingKey = "id")
data class DeferInteractionTaskCommand(
  @TargetEntityId
  override val id: String,
  override val sourceReference: SourceReference,
  override val taskDefinitionKey: String,
  val followUpDate: Date
): InteractionTaskCommand

/**
 * Set follow-up date for the task.
 */
@Command(routingKey = "id")
data class UndeferInteractionTaskCommand(
  @TargetEntityId
  override val id: String,
  override val sourceReference: SourceReference,
  override val taskDefinitionKey: String
): InteractionTaskCommand
