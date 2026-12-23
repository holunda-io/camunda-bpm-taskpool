package io.holunda.camunda.taskpool.compatibility

import com.fasterxml.jackson.databind.module.SimpleModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.eventsourcing.eventstore.EventStorageEngine
import org.axonframework.eventsourcing.eventstore.SourcingCondition
import org.axonframework.messaging.core.Context
import org.axonframework.messaging.core.MessageStream
import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.core.QualifiedName
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.eventhandling.processing.streaming.token.GlobalSequenceTrackingToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.TrackingToken
import org.axonframework.messaging.eventstreaming.EventCriteria
import org.axonframework.messaging.eventstreaming.StreamingCondition
import org.axonframework.messaging.eventstreaming.Tag
import org.camunda.bpm.engine.variable.VariableMap
import org.camunda.bpm.engine.variable.impl.VariableMapImpl
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

internal class ProcessDefinitionCompatibilityStorageEngineTest {
  private val delegate: EventStorageEngine = mock()
  private val mapper = jacksonObjectMapper().registerModule(SimpleModule().apply {
    addAbstractTypeMapping(VariableMap::class.java, VariableMapImpl::class.java)
  })
  private val adapter = ProcessDefinitionCompatibilityStorageEngine(delegate, mapper)
  private val criteria = EventCriteria.havingTags("ProcessDefinitionAggregate", "id")
    .andBeingOneOfTypes(ProcessDefinitionCompatibilityStorageEngine.CURRENT_NAME)
  private val json = """{"processDefinitionId":"id","processDefinitionKey":"key","processDefinitionVersion":1,
    "applicationName":"taskpool","processName":"Name","processVersionTag":null,
    "processDescription":null,"formKey":null,"startableFromTasklist":false,
    "candidateStarterUsers":["user"],"candidateStarterGroups":[] }""".trimIndent()

  @Test
  fun `source normalizes historic JSON before routing and preserves null metadata and context`() {
    val original = GenericEventMessage(MessageType(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME, "0.0.0"),
      json.toByteArray(), mapOf("trace" to "original", "nullable" to null))
    val token = GlobalSequenceTrackingToken(37)
    whenever(delegate.source(any(), isNull())).thenReturn(MessageStream.just(original as EventMessage) {
      Context.with(TrackingToken.RESOURCE_KEY, token)
    })
    val condition = SourcingCondition.conditionFor(criteria)
    val entry = adapter.source(condition).next().orElseThrow()
    val transformed = entry.message()
    assertThat(transformed.type()).isEqualTo(MessageType(ProcessDefinitionRegisteredEvent::class.java, "2"))
    val payload = transformed.payload() as ProcessDefinitionRegisteredEvent
    assertThat(payload.processDefinitionId).isEqualTo("id")
    assertThat(payload.candidateStarterUsers).containsExactly("user")
    assertThat(payload.payload).isEmpty()
    assertThat(transformed.identifier()).isEqualTo(original.identifier())
    assertThat(transformed.timestamp()).isEqualTo(original.timestamp())
    assertThat(transformed.metadata()).isEqualTo(original.metadata())
    assertThat(entry.getResource(TrackingToken.RESOURCE_KEY)).isEqualTo(token)
    assertThat(entry.getResource(ProcessDefinitionCompatibilityStorageEngine.ORIGINAL_MESSAGE_TYPE)).isEqualTo(original.type())
    assertThat(original.type().name()).isEqualTo(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME)
    val captured = argumentCaptor<SourcingCondition>()
    verify(delegate).source(captured.capture(), isNull())
    assertThat(captured.firstValue.strategy()).isSameAs(condition.strategy())
    val expanded = captured.firstValue.criteria()
    val tag = setOf(Tag("ProcessDefinitionAggregate", "id"))
    assertThat(expanded.matches(QualifiedName(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME), tag)).isTrue()
    assertThat(expanded.matches(QualifiedName(ProcessDefinitionCompatibilityStorageEngine.CURRENT_NAME), tag)).isTrue()
    assertThat(expanded.matches(QualifiedName("unrelated"), tag)).isFalse()
    assertThat(expanded.matches(QualifiedName(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME), setOf(Tag("ProcessDefinitionAggregate", "other")))).isFalse()
  }

  @Test
  fun `stream preserves position while expanding aliases and keeps existing variable payload`() {
    val bytes = json.replace("\"candidateStarterGroups\":[]", "\"candidateStarterGroups\":[],\"payload\":{\"existing\":\"value\"}").toByteArray()
    val original = GenericEventMessage(MessageType(ProcessDefinitionRegisteredEvent::class.java, "1"), bytes)
    whenever(delegate.stream(any())).thenReturn(MessageStream.just(original as EventMessage))
    val position = GlobalSequenceTrackingToken(12)
    val read = adapter.stream(StreamingCondition.conditionFor(position, criteria))
    val payload = read.next().orElseThrow().message().payload() as ProcessDefinitionRegisteredEvent
    assertThat(payload.payload["existing"]).isEqualTo("value")
    val captured = argumentCaptor<StreamingCondition>()
    verify(delegate).stream(captured.capture())
    assertThat(captured.firstValue.position()).isSameAs(position)
    assertThat(captured.firstValue.criteria().matches(QualifiedName(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME), setOf(Tag("ProcessDefinitionAggregate", "id")))).isTrue()
  }

  @ParameterizedTest
  @ValueSource(strings = ["<xml/>", "{}", "{\"processDefinitionId\":\"id\",\"processDefinitionId\":\"other\"}", "{} {}"])
  fun `rejects unsupported historic JSON and XML`(bytes: String) {
    whenever(delegate.source(any(), isNull())).thenReturn(MessageStream.just(
      GenericEventMessage(MessageType(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME, "0.0.0"), bytes) as EventMessage))
    assertThatThrownBy { adapter.source(SourcingCondition.conditionFor(criteria)).next() }
      .isInstanceOf(IllegalArgumentException::class.java)
  }

  @ParameterizedTest
  @ValueSource(strings = ["duplicate", "trailing", "unknown"])
  fun `rejects ambiguous otherwise valid JSON`(mutation: String) {
    val bytes = when (mutation) {
      "duplicate" -> json.replace("\"processDefinitionId\":\"id\"", "\"processDefinitionId\":\"id\",\"processDefinitionId\":\"other\"")
      "trailing" -> "$json {}"
      else -> json.replaceFirst("{", "{\"unexpected\":true,")
    }
    whenever(delegate.source(any(), isNull())).thenReturn(MessageStream.just(
      GenericEventMessage(MessageType(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME, "0.0.0"), bytes) as EventMessage))
    assertThatThrownBy { adapter.source(SourcingCondition.conditionFor(criteria)).next() }
      .isInstanceOf(IllegalArgumentException::class.java).hasMessageContaining("Invalid or unsupported")
  }

  @Test
  fun `rejects unknown revisions and oversized historic payloads`() {
    for (event in listOf(
      GenericEventMessage(MessageType(ProcessDefinitionRegisteredEvent::class.java, "future"), json),
      GenericEventMessage(MessageType(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME, "1"), json),
      GenericEventMessage(MessageType(ProcessDefinitionCompatibilityStorageEngine.LEGACY_NAME, "0.0.0"), ByteArray(1_048_577)))) {
      whenever(delegate.source(any(), isNull())).thenReturn(MessageStream.just(event as EventMessage))
      assertThatThrownBy { adapter.source(SourcingCondition.conditionFor(criteria)).next() }.isInstanceOf(IllegalArgumentException::class.java)
    }
  }

  @Test
  fun `passes current events and unrelated events through without provenance changes`() {
    for (type in listOf(MessageType(ProcessDefinitionRegisteredEvent::class.java, "2"), MessageType("unrelated", "future"))) {
      val original = GenericEventMessage(type, json)
      whenever(delegate.source(any(), isNull())).thenReturn(MessageStream.just(original as EventMessage))
      val entry = adapter.source(SourcingCondition.conditionFor(EventCriteria.havingAnyTag())).next().orElseThrow()
      assertThat(entry.message()).isSameAs(original)
      assertThat(entry.getResource(ProcessDefinitionCompatibilityStorageEngine.ORIGINAL_MESSAGE_TYPE)).isNull()
    }
  }

}
