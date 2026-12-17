package io.holunda.polyflow.view.jpa

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.holunda.camunda.taskpool.api.business.DataEntryCreatedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryUpdatedEvent
import io.holunda.polyflow.view.jpa.data.DataEntryEntity
import io.holunda.polyflow.view.jpa.data.DataEntryRepository
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.core.Message
import org.axonframework.messaging.core.MessageTypeResolver
import org.axonframework.messaging.core.annotation.HandlerDefinition
import org.axonframework.messaging.core.annotation.ParameterResolverFactory
import org.axonframework.messaging.core.configuration.MessagingConfigurer
import org.axonframework.messaging.core.unitofwork.UnitOfWorkFactory
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.eventhandling.annotation.AnnotatedEventHandlingComponent
import org.axonframework.messaging.eventhandling.conversion.EventConverter
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.Optional
import java.util.concurrent.TimeUnit
import java.util.UUID

internal class NativeDataEntryTimestampTest {
  @ParameterizedTest
  @ValueSource(booleans = [false, true])
  fun `native timestamp injection persists the message timestamp and ignores an older event`(update: Boolean) {
    val repository: DataEntryRepository = mock()
    whenever(repository.findById(any())).thenReturn(Optional.empty())
    whenever(repository.save(any<DataEntryEntity>())).thenAnswer { it.arguments[0] }
    val service = JpaPolyflowViewDataEntryService(repository, jacksonObjectMapper(), mock<QueryUpdateEmitter>(),
      PolyflowJpaViewProperties(payloadAttributeColumnLength = null))
    val configuration = MessagingConfigurer.create().build()
    configuration.start()
    try {
      val handler = AnnotatedEventHandlingComponent(service,
        configuration.getComponent(ParameterResolverFactory::class.java), configuration.getComponent(HandlerDefinition::class.java),
        configuration.getComponent(MessageTypeResolver::class.java), configuration.getComponent(EventConverter::class.java))
      val payload = if (update) DataEntryUpdatedEvent("invoice", "4711", "Invoice", "test", "updated")
        else DataEntryCreatedEvent("invoice", "4711", "Invoice", "test", "created")
      val type = configuration.getComponent(MessageTypeResolver::class.java).resolveOrThrow(payload)
      val timestamp = Instant.parse("2024-01-02T03:04:05Z")
      val factory = configuration.getComponent(UnitOfWorkFactory::class.java)
      fun dispatch(at: Instant) {
        val message = GenericEventMessage(UUID.randomUUID().toString(), type, payload, mapOf("projectionRevision" to "7"), at)
        factory.create().executeWithResult { context ->
          handler.handle(message, Message.addToContext(context, message)).asCompletableFuture().thenApply { Unit }
        }.get(5, TimeUnit.SECONDS)
      }
      dispatch(timestamp)
      val saved = argumentCaptor<DataEntryEntity>()
      verify(repository).save(saved.capture())
      assertThat(saved.firstValue.versionTimestamp).isEqualTo(timestamp.toEpochMilli())
      assertThat(saved.firstValue.revision).isEqualTo(7)
      whenever(repository.findById(eq(saved.firstValue.dataEntryId))).thenReturn(Optional.of(saved.firstValue))
      dispatch(timestamp.minusSeconds(1))
      verify(repository, times(1)).save(any<DataEntryEntity>())
    } finally {
      configuration.shutdown()
    }
  }
}
