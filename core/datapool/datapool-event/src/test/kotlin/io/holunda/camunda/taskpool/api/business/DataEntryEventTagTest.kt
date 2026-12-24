package io.holunda.camunda.taskpool.api.business

import org.assertj.core.api.Assertions.assertThat
import org.axonframework.eventsourcing.eventstore.AnnotationBasedTagResolver
import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.eventhandling.annotation.Event
import org.axonframework.messaging.eventstreaming.Tag
import org.junit.jupiter.api.Test

internal class DataEntryEventTagTest {

  @Test
  fun `all data entry events identify the complete aggregate identity`() {
    val change = DataEntryChange(
      entryType = "invoice", entryId = "4711", type = "Invoice", applicationName = "accounting", name = "Invoice 4711"
    )
    val events = listOf(
      CreateDataEntryCommand(change).createdEvent(),
      UpdateDataEntryCommand(change).updatedEvent(),
      DataEntryDeletedEvent(change.entryType, change.entryId),
      DataEntryAnonymizedEvent(change.entryType, change.entryId, "anonymous")
    )

    events.forEach { event ->
      val tags = AnnotationBasedTagResolver().resolve(GenericEventMessage(MessageType(event.javaClass), event))
      assertThat(tags).containsExactly(Tag("DataEntryAggregate", dataIdentityString(change.entryType, change.entryId)))
    }
  }

  @Test
  fun `different entries of the same type have separate streams`() {
    val first = DataEntryDeletedEvent("invoice", "4711")
    val second = DataEntryDeletedEvent("invoice", "4712")
    val resolver = AnnotationBasedTagResolver()

    assertThat(resolver.resolve(GenericEventMessage(MessageType(first.javaClass), first)))
      .doesNotContainAnyElementsOf(resolver.resolve(GenericEventMessage(MessageType(second.javaClass), second)))
  }

  @Test
  fun `existing event revisions are retained`() {
    assertThat(DataEntryCreatedEvent::class.java.getAnnotation(Event::class.java).version).isEqualTo("2")
    assertThat(DataEntryUpdatedEvent::class.java.getAnnotation(Event::class.java).version).isEqualTo("2")
    assertThat(DataEntryDeletedEvent::class.java.getAnnotation(Event::class.java).version).isEqualTo("1")
    assertThat(DataEntryAnonymizedEvent::class.java.getAnnotation(Event::class.java).version).isEqualTo("1")
  }
}
