package io.holunda.polyflow.datapool.core.business

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.camunda.taskpool.api.business.*
import io.holunda.polyflow.datapool.core.DataPoolCoreAxonConfiguration
import io.holunda.polyflow.datapool.core.DeletionStrategy
import org.axonframework.eventsourcing.AggregateDeletedException
import org.axonframework.eventsourcing.annotation.EventSourcingHandler
import org.axonframework.extension.spring.stereotype.EventSourced
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.axonframework.messaging.eventhandling.gateway.EventAppender
import org.axonframework.modelling.entity.AggregateLifecycle
import org.springframework.beans.factory.annotation.Autowired

private val logger = KotlinLogging.logger {}

/**
 * Aggregate representing a data entry.
 * Currently, it has no state.
 * The aggregate is manually created by the CreateOrUpdateCommandHandler.
 */
// TODO(axon4to5): reconfigure snapshot trigger — AF4 had snapshotTriggerDefinition = DataPoolCoreAxonConfiguration.DATA_ENTRY_SNAPSHOTTER
@EventSourced(tagKey = "DataEntryAggregate", idType = String::class.java)
class DataEntryAggregate() {

  private lateinit var dataIdentity: String
  private var deleted: Boolean = false

  /**
   * Handle creation of data entry aggregate.
   */
  @CommandHandler
  constructor(command: CreateDataEntryCommand) : this() {
    AggregateLifecycle.apply(
      command.createdEvent()
    )
  }

  /**
   * Handle update.
   */
  @CommandHandler
  fun handle(command: UpdateDataEntryCommand, @Autowired deletionStrategy: DeletionStrategy, eventAppender: EventAppender) {
    if (deletionStrategy.strictMode()) {
      if (deleted) {
        throw AggregateDeletedException(this.dataIdentity, "The data entry has already been deleted")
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
        throw AggregateDeletedException(this.dataIdentity, "The data entry has already been deleted")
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
        throw AggregateDeletedException(this.dataIdentity, "The data entry has already been deleted")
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
