package io.holunda.polyflow.datapool.sender

import com.fasterxml.jackson.databind.ObjectMapper
import io.holunda.camunda.taskpool.api.business.*
import io.holunda.camunda.variable.serializer.serialize
import io.holunda.polyflow.datapool.DataEntrySenderProperties
import io.holunda.polyflow.datapool.projector.DataEntryProjectionSupplier
import io.holunda.polyflow.datapool.projector.DataEntryProjector
import org.axonframework.messaging.commandhandling.CommandMessage
import org.axonframework.messaging.commandhandling.GenericCommandMessage
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.core.annotation.AnnotationMessageTypeResolver
import org.camunda.bpm.engine.variable.VariableMap

// FIXME: reason about the API and refactor it...
/**
 * Simple data entry command sender.
 */
abstract class AbstractDataEntryCommandSender(
  val properties: DataEntrySenderProperties,
  private val dataEntryProjector: DataEntryProjector,
  private val objectMapper: ObjectMapper
) : DataEntryCommandSender {

  private val messageTypeResolver = AnnotationMessageTypeResolver()

  /**
   * Java-friendly overload with default command details.
   */
  override fun sendDataEntryChange(
    entryType: EntryType,
    entryId: EntryId,
    payload: Any,
    name: String,
    description: String?,
    type: String,
    state: DataEntryState
  ) = sendDataEntryChange(
    entryType = entryType,
    entryId = entryId,
    payload = payload,
    name = name,
    description = description,
    type = type,
    state = state,
    modification = Modification.now(),
    correlations = newCorrelations(),
    authorizationChanges = listOf(),
    metaData = Metadata.emptyInstance()
  )

  override fun sendDataEntryChange(
    entryType: EntryType,
    entryId: EntryId,
    payload: Any,
    name: String,
    description: String?,
    type: String,
    state: DataEntryState,
    modification: Modification,
    correlations: CorrelationMap,
    authorizationChanges: List<AuthorizationChange>,
    metaData: Metadata
  ) {

    val dataEntryProjectionSupplier: DataEntryProjectionSupplier? = dataEntryProjector.getProjection(entryType)

    val command = CreateOrUpdateDataEntryCommand(
      dataEntryProjectionSupplier?.get()?.apply(entryId, payload) ?: DataEntryChange(
        entryType = entryType,
        entryId = entryId,
        payload = if (properties.serializePayload) {
          serialize(payload = payload, mapper = objectMapper)
        } else {
          if (payload is VariableMap) {
            payload
          } else {
            throw IllegalArgumentException("Property for payload serialization is set to false, expected payload must be VariableMap but it was ${payload.javaClass.canonicalName}")
          }
        },
        correlations = correlations,
        name = name,
        type = type,
        description = description,
        authorizationChanges = authorizationChanges,
        applicationName = properties.applicationName,
        state = state,
        modification = modification
      )
    )
    this.sendDataEntryChange(command = command, metaData = metaData)
  }

  override fun sendDataEntryChange(command: CreateOrUpdateDataEntryCommand, metaData: Metadata) {
    if (properties.enabled) {
      val message = commandMessage(command, metaData)
      send(message)
    } else {
      DataEntryCommandSender.logger.debug { "Would have sent change command $command" }
    }
  }

  override fun sendDataEntryDelete(command: DeleteDataEntryCommand, metaData: Metadata) {
    if (properties.enabled) {
      val message = commandMessage(command, metaData)
      send(message)
    } else {
      DataEntryCommandSender.logger.debug{ "Would have sent delete command $command" }
    }
  }

  override fun sendDataEntryAnonymize(command: AnonymizeDataEntryCommand, metaData: Metadata) {
    if (properties.enabled) {
      val message = commandMessage(command, metaData)
      send(message)
    } else {
      DataEntryCommandSender.logger.debug { "Would have sent anonymize command $command" }
    }
  }

  private fun commandMessage(command: Any, metadata: Metadata): CommandMessage =
    GenericCommandMessage(messageTypeResolver.resolveOrThrow(command), command, metadata.mapValues { (key, value) ->
      requireNotNull(value) { "Command metadata '$key' must not be null" }
    })

  /**
   * Sends a command message.
   * @param command command message to send.
   */
  abstract fun send(command: CommandMessage)
}

