package io.holunda.camunda.taskpool.api.process.variable

import io.holunda.camunda.taskpool.api.process.definition.*
import io.holunda.camunda.taskpool.api.process.instance.*
import io.holunda.camunda.taskpool.api.task.*
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.eventsourcing.eventstore.AnnotationBasedTagResolver
import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.eventhandling.annotation.Event
import org.axonframework.messaging.eventstreaming.Tag
import org.junit.jupiter.api.Test

internal class ProcessVariablesEventTagTest {

  @Test
  fun `variable events use instance identity even when execution identity differs`() {
    val reference = ProcessReference("instance-1", "execution-2", "definition-3", "definition", "Process", "app", null)
    val event = ProcessVariablesChangedEvent(reference, emptyList())

    assertThat(AnnotationBasedTagResolver().resolve(GenericEventMessage(MessageType(event.javaClass), event)))
      .containsExactly(Tag("ProcessInstanceAggregate", "instance-1"))
  }

  @Test
  fun `taskpool event revisions survive the annotation migration`() {
    val versions = mapOf(
      ProcessDefinitionRegisteredEvent::class.java to "2",
      ProcessDefinitionSuspendedEvent::class.java to "2",
      ProcessDefinitionActivatedEvent::class.java to "2",
      ProcessDefinitionUnregisteredEvent::class.java to "2",
      ProcessInstanceStartedEvent::class.java to "2",
      ProcessInstanceEndedEvent::class.java to "3",
      ProcessInstanceCancelledEvent::class.java to "2",
      ProcessInstanceSuspendedEvent::class.java to "2",
      ProcessInstanceResumedEvent::class.java to "2",
      ProcessVariablesChangedEvent::class.java to "1",
      TaskCreatedEngineEvent::class.java to "4",
      TaskAssignedEngineEvent::class.java to "4",
      TaskCompletedEngineEvent::class.java to "4",
      TaskDeletedEngineEvent::class.java to "4",
      TaskAttributeUpdatedEngineEvent::class.java to "6",
      TaskCandidateGroupChanged::class.java to "4",
      TaskCandidateUserChanged::class.java to "4",
      TaskClaimedEvent::class.java to "4",
      TaskUnclaimedEvent::class.java to "4",
      TaskToBeCompletedEvent::class.java to "4",
      TaskDeferredEvent::class.java to "4",
      TaskUndeferredEvent::class.java to "4"
    )
    versions.forEach { (eventType, version) ->
      assertThat(eventType.getAnnotation(Event::class.java).version).describedAs(eventType.simpleName).isEqualTo(version)
    }
  }
}
