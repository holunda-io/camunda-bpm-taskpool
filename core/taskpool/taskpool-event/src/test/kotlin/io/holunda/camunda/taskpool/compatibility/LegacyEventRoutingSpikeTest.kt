package io.holunda.camunda.taskpool.compatibility

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.messaging.core.Message
import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.core.MessageTypeResolver
import org.axonframework.messaging.core.annotation.HandlerDefinition
import org.axonframework.messaging.core.annotation.ParameterResolverFactory
import org.axonframework.messaging.core.configuration.MessagingConfigurer
import org.axonframework.messaging.core.unitofwork.UnitOfWorkFactory
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.eventhandling.NoHandlerForEventException
import org.axonframework.messaging.eventhandling.annotation.AnnotatedEventHandlingComponent
import org.axonframework.messaging.eventhandling.annotation.EventHandler
import org.axonframework.messaging.eventhandling.conversion.EventConverter
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.lang.reflect.Type
import java.time.Instant
import java.util.concurrent.TimeUnit

internal class LegacyEventRoutingSpikeTest {
  @Test
  fun `historic type needs normalization before routing and the conversion path receives payload only`() {
    // Same missing-payload JSON shape as the disabled ProcessDefinitionUpcasterTest.
    val json = """
      {"processDefinitionId":"id","processDefinitionKey":"key","processDefinitionVersion":0,
       "applicationName":"taskpool","processName":"My name","processVersionTag":null,
       "processDescription":"description","formKey":null,"startableFromTasklist":false,
       "candidateStarterUsers":[],"candidateStarterGroups":[]}
    """.trimIndent()
    val configuration = MessagingConfigurer.create().build()
    configuration.start()
    try {
      val converter: EventConverter = mock()
      val mapper = jacksonObjectMapper()
      whenever(converter.convert<ProcessDefinitionRegisteredEvent>(any(), eq(ProcessDefinitionRegisteredEvent::class.java as Type)))
        .thenAnswer { mapper.readValue(it.arguments[0] as String, ProcessDefinitionRegisteredEvent::class.java) }
      val target = RecordingHandler()
      val handler = AnnotatedEventHandlingComponent(target,
        configuration.getComponent(ParameterResolverFactory::class.java), configuration.getComponent(HandlerDefinition::class.java),
        configuration.getComponent(MessageTypeResolver::class.java), converter)
      val factory = configuration.getComponent(UnitOfWorkFactory::class.java)
      val historicType = MessageType("io.holunda.camunda.taskpool.api.task.ProcessDefinitionRegisteredEvent", "0")
      val historic = GenericEventMessage("historic-event", historicType, json, mapOf("original" to "metadata"), Instant.EPOCH)
      fun dispatch(event: EventMessage) = factory.create().executeWithResult { context ->
        handler.handle(event, Message.addToContext(context, event)).asCompletableFuture().thenApply { Unit }
      }.get(5, TimeUnit.SECONDS)

      assertThatThrownBy { dispatch(historic) }.hasRootCauseInstanceOf(NoHandlerForEventException::class.java)
      verifyNoInteractions(converter)
      assertThat(target.events).isEmpty()

      // Test-only normalization at the boundary, not a production upcaster.
      val normalized = GenericEventMessage(historic.identifier(),
        MessageType(ProcessDefinitionRegisteredEvent::class.java, historicType.version()), historic.payload(),
        historic.metadata().mapValues { requireNotNull(it.value) }, historic.timestamp())
      dispatch(normalized)
      verify(converter).convert<ProcessDefinitionRegisteredEvent>(json, ProcessDefinitionRegisteredEvent::class.java as Type)
      assertThat(target.events).hasSize(1)
      assertThat(target.events.single().processDefinitionId).isEqualTo("id")
      assertThat(target.events.single().payload).isEmpty()
      assertThat(normalized.identifier()).isEqualTo(historic.identifier())
      assertThat(normalized.timestamp()).isEqualTo(historic.timestamp())
      assertThat(normalized.metadata()).isEqualTo(historic.metadata())
      assertThat(normalized.type().version()).isEqualTo("0")
      assertThat(historic.type()).isEqualTo(historicType)
    } finally {
      configuration.shutdown()
    }
  }

  private class RecordingHandler {
    val events = mutableListOf<ProcessDefinitionRegisteredEvent>()

    @EventHandler
    fun on(event: ProcessDefinitionRegisteredEvent) {
      events += event
    }
  }
}
