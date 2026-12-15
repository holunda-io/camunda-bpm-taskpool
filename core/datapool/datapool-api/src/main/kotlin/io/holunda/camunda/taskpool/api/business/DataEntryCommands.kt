package io.holunda.camunda.taskpool.api.business

import org.axonframework.messaging.commandhandling.annotation.Command
import org.axonframework.modelling.annotation.TargetEntityId

/**
 * Create or update data entry command.
 */
@Command(routingKey = "dataIdentity")
data class CreateOrUpdateDataEntryCommand(
  val dataEntryChange: DataEntryChange,
  @TargetEntityId
  val dataIdentity: String = dataIdentityString(entryType = dataEntryChange.entryType, entryId = dataEntryChange.entryId)
)

/**
 * Internal command to create the aggregate.
 */
@Command(routingKey = "dataIdentity")
data class CreateDataEntryCommand(
  val dataEntryChange: DataEntryChange,
  @TargetEntityId
  val dataIdentity: String = dataIdentityString(entryType = dataEntryChange.entryType, entryId = dataEntryChange.entryId)
)

/**
 * Internal command to update the aggregate.
 */
@Command(routingKey = "dataIdentity")
data class UpdateDataEntryCommand(
  val dataEntryChange: DataEntryChange,
  @TargetEntityId
  val dataIdentity: String = dataIdentityString(entryType = dataEntryChange.entryType, entryId = dataEntryChange.entryId)
)

/**
 * Command to delete the aggregate.
 */
@Command(routingKey = "dataIdentity")
data class DeleteDataEntryCommand(
  /**
   * Entry id.
   */
  val entryId: EntryId,
  /**
   * Entry type.
   */
  val entryType: EntryType,
  /**
   * Modification information to mark the deletion state.
   */
  val modification: Modification = Modification.NONE,
  /**
   * Final state.
   */
  val state: DataEntryState = ProcessingType.DELETED.of(""),
  /**
   * Addressing information.
   */
  @TargetEntityId
  val dataIdentity: String = dataIdentityString(entryType = entryType, entryId = entryId),
)

/**
 * Command to anonymize the aggregate.
 */
@Command(routingKey = "dataIdentity")
data class AnonymizeDataEntryCommand(
  /**
   * Entry id.
   */
  val entryId: EntryId,

  /**
   * Entry type.
   */
  val entryType: EntryType,

  /**
   * The username that will replace the current username(s) in the protocol of the data entry
   */
  val anonymizedUsername: String,

  /**
   * Usernames that should be excluded from the anonymization. For example "SYSTEM"
   */
  val excludedUsernames: List<String> = listOf(),

  /**
   * Modification information.
   */
  val anonymizeModification: Modification = Modification.NONE,

  /**
   * Addressing information.
   */
  @TargetEntityId
  val dataIdentity: String = dataIdentityString(entryType = entryType, entryId = entryId),
)
