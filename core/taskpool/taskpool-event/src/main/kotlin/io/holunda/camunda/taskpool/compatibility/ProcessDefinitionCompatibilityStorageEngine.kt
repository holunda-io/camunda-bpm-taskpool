package io.holunda.camunda.taskpool.compatibility

import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent
import org.axonframework.eventsourcing.eventstore.EventStorageEngine
import org.axonframework.eventsourcing.eventstore.SourcingCondition
import org.axonframework.messaging.core.Context.ResourceKey
import org.axonframework.messaging.core.MessageStream
import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.core.QualifiedName
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.eventstreaming.EventCriteria
import org.axonframework.messaging.eventstreaming.StreamingCondition

/**
 * Reads historic process-definition registration JSON before native handler routing.
 * Explicitly wrap a compatible aggregate event engine; no automatic registration occurs.
 * The supplied mapper must contain Kotlin and the application's VariableMap configuration.
 * Other event families and writes are delegated without transformation.
 */
class ProcessDefinitionCompatibilityStorageEngine(
  private val delegate: EventStorageEngine,
  objectMapper: ObjectMapper
) : EventStorageEngine by delegate {
  private val reader = objectMapper.copy()
    .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
    .readerFor(ProcessDefinitionRegisteredEvent::class.java)
    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)

  /**
   * Names and provenance shared with consumers of transformed streams.
   */
  companion object {
    /**
     * Historic name stored by unversioned process-definition registrations.
     */
    const val LEGACY_NAME = "io.holunda.camunda.taskpool.api.task.ProcessDefinitionRegisteredEvent"

    /**
     * Name understood by the current event and aggregate handlers.
     */
    const val CURRENT_NAME = "io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent"

    /**
     * Original native read type, including the 0.0.0 sentinel for missing stored revisions.
     */
    val ORIGINAL_MESSAGE_TYPE: ResourceKey<MessageType> = ResourceKey.withLabel("polyflow.original-process-definition-type")

    private const val MAX_PAYLOAD_BYTES = 1_048_576
    private val aliases = setOf(QualifiedName(LEGACY_NAME), QualifiedName(CURRENT_NAME))
  }

  override fun source(condition: SourcingCondition): MessageStream<EventMessage> = source(condition, null)

  override fun source(condition: SourcingCondition, context: ProcessingContext?): MessageStream<EventMessage> =
    delegate.source(condition.withCriteria(expandAliases(condition.criteria())), context).map(::adapt)

  override fun stream(condition: StreamingCondition): MessageStream<EventMessage> =
    delegate.stream(condition.withCriteria(expandAliases(condition.criteria()))).map(::adapt)

  private fun expandAliases(criteria: EventCriteria): EventCriteria {
    val clauses = criteria.flatten()
    if (clauses.none { clause -> clause.types().any { it in aliases } }) return criteria
    return EventCriteria.either(clauses.map { clause ->
      if (clause.types().none { it in aliases }) clause
      else EventCriteria.havingTags(clause.tags()).andBeingOneOfTypes(clause.types() + aliases)
    })
  }

  private fun adapt(entry: MessageStream.Entry<EventMessage>): MessageStream.Entry<EventMessage> {
    val event = entry.message()
    val name = event.type().name()
    if (name != LEGACY_NAME && name != CURRENT_NAME) return entry
    val version = event.type().version()
    if (name == CURRENT_NAME && version == "2") return entry
    require((name == LEGACY_NAME && version == "0.0.0") ||
      (name == CURRENT_NAME && version in setOf("0.0.0", "1"))) {
      "Unsupported process-definition type/revision: $name/$version."
    }
    val bytes = when (val payload = event.payload()) {
      is ByteArray -> payload
      is String -> payload.toByteArray(Charsets.UTF_8)
      else -> throw IllegalArgumentException("Historic process-definition payload must contain serialized JSON.")
    }
    require(bytes.size <= MAX_PAYLOAD_BYTES) { "Historic process-definition payload exceeds one MiB." }
    require(bytes.toString(Charsets.UTF_8).trimStart().startsWith("{")) {
      "Historic process-definition payload must contain JSON; XML is unsupported."
    }
    val payload = try {
      reader.readValue<ProcessDefinitionRegisteredEvent>(bytes)
    } catch (_: Exception) {
      throw IllegalArgumentException("Invalid or unsupported process-definition JSON; check the configured mapper and historic shape.")
    }
    // Framework's reconstruction constructor declares non-null map values, although Metadata permits null.
    // Retain the immutable metadata map verbatim; do not remove or stringify its null values.
    @Suppress("UNCHECKED_CAST")
    val metadata = event.metadata() as Map<String, String>
    val transformed: EventMessage = GenericEventMessage(event.identifier(), MessageType(CURRENT_NAME, "2"), payload, metadata, event.timestamp())
    return entry.map { transformed }.withResource(ORIGINAL_MESSAGE_TYPE, event.type())
  }
}
