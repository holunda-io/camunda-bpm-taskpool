package io.holunda.camunda.taskpool.api.process.variable

import io.holunda.camunda.taskpool.api.task.SourceReference
import org.axonframework.eventsourcing.annotation.EventTag
import org.axonframework.messaging.eventhandling.annotation.Event

/**
 * Variable has been changed.
 */
@Event(version = "1")
data class ProcessVariablesChangedEvent(
  val sourceReference: SourceReference,
  val variableChanges: List<ProcessVariableChange>
) {
  /**
   * Identifies the process-instance stream for this variable change.
   */
  @EventTag(key = "ProcessInstanceAggregate")
  fun processInstanceId(): String = sourceReference.instanceId
}
