package io.holunda.polyflow.datapool.core.business

import com.fasterxml.jackson.annotation.JsonAutoDetect
import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.camunda.taskpool.api.business.*
import io.holunda.polyflow.datapool.core.DeletionStrategy
import org.axonframework.modelling.repository.EntityNotFoundException
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator
import org.axonframework.eventsourcing.annotation.EventSourcingHandler
import org.axonframework.eventsourcing.annotation.EventSourcedEntity
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.axonframework.messaging.eventhandling.gateway.EventAppender
import org.springframework.beans.factory.annotation.Autowired

private val logger = KotlinLogging.logger {}

/**
 * Aggregate representing a data entry.
 * Stores identity and deletion state for command validation.
 */
@EventSourcedEntity(tagKey = "DataEntryAggregate")
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY, getterVisibility = JsonAutoDetect.Visibility.NONE, isGetterVisibility = JsonAutoDetect.Visibility.NONE)
class DataEntryAggregate @EntityCreator constructor() {

  private lateinit var dataIdentity: String
  private var deleted: Boolean = false

  /**
   * Whether the entity has received its creation event.
   */
  fun hasCreationEvent(): Boolean = this::dataIdentity.isInitialized

  /**
   * Factory commands for new entries.
   */
  companion object {
    /**
     * Creates an entry and records its initial event.
     */
    @JvmStatic
    @CommandHandler
    fun create(command: CreateDataEntryCommand, eventAppender: EventAppender): String {
      eventAppender.append(command.createdEvent())
      return command.dataIdentity
    }
  }

  /**
   * Handle update.
   */
  @CommandHandler
  fun handle(command: UpdateDataEntryCommand, @Autowired deletionStrategy: DeletionStrategy, eventAppender: EventAppender) {
    if (deletionStrategy.strictMode()) {
      if (deleted) {
        throw EntityNotFoundException(this.dataIdentity, "The data entry has already been deleted")
      }
    }
    eventAppender.append(command.updatedEvent())
  }

  /**
   * Handle delete.
   */
  @CommandHandler
  fun handle(command: DeleteDataEntryCommand, @Autowired deletionStrategy: DeletionStrategy, eventAppender: EventAppender) {
    if (deletionStrategy.strictMode()) {
      if (deleted) {
        throw EntityNotFoundException(this.dataIdentity, "The data entry has already been deleted")
      }
    }
    eventAppender.append(command.deletedEvent())
  }

  /**
   * Handle anonymize.
   */
  @CommandHandler
  fun handle(command: AnonymizeDataEntryCommand, @Autowired deletionStrategy: DeletionStrategy, eventAppender: EventAppender) {
    if (deletionStrategy.strictMode()) {
      if (deleted) {
        throw EntityNotFoundException(this.dataIdentity, "The data entry has already been deleted")
      }
    }
    eventAppender.append(command.anonymizeEvent())
  }

  /**
   * React on created event.
   */
  @EventSourcingHandler
  fun on(event: DataEntryCreatedEvent) {
    this.dataIdentity = dataIdentityString(entryType = event.entryType, entryId = event.entryId)
    if (this.deleted) {
      this.deleted = false
    }
    if (logger.isDebugEnabled()) {
      logger.debug { "Created $dataIdentity." }
    }
    if (logger.isTraceEnabled()) {
      logger.trace { "Created $dataIdentity with: $event" }
    }
  }

  /**
   * React on updated event.
   */
  @EventSourcingHandler
  fun on(event: DataEntryUpdatedEvent) {
    if (this.deleted) {
      this.deleted = false
    }
    if (logger.isDebugEnabled()) {
      logger.debug { "Updated $dataIdentity." }
    }
    if (logger.isTraceEnabled()) {
      logger.trace { "Updated $dataIdentity with: $event" }
    }
  }

  /**
   * React on deleted event.
   */
  @EventSourcingHandler
  fun on(event: DataEntryDeletedEvent) {
    if (logger.isDebugEnabled()) {
      logger.debug { "Deleted $dataIdentity." }
    }
    if (logger.isTraceEnabled()) {
      logger.trace { "Deleted $dataIdentity with: $event" }
    }
    // Don't use AggregateLifecycle.markDeleted() because then the combination of entryType / entryId is then really deleted forever
    this.deleted = true
  }
}
