package io.holunda.polyflow.view.simple.service

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.view.query.QueryResponseMessages
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.camunda.taskpool.api.business.*
import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.filter.createDataEntryPredicates
import io.holunda.polyflow.view.filter.filterByPredicate
import io.holunda.polyflow.view.filter.toCriteria
import io.holunda.polyflow.view.query.data.*
import io.holunda.polyflow.view.sort.dataComparator
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.core.annotation.Namespace
import org.axonframework.messaging.eventhandling.annotation.EventHandler
import org.axonframework.messaging.queryhandling.QueryResponseMessage
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.queryhandling.annotation.QueryHandler
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

private val logger = KotlinLogging.logger {}

/**
 * Data entry in-memory projection.
 */
@Component
@Namespace(SimpleServiceViewProcessingGroup.PROCESSING_GROUP)
class SimpleDataEntryService(
  private val queryUpdateEmitter: QueryUpdateEmitter,
  private val revisionSupport: RevisionSupport = RevisionSupport(),
  private val dataEntries: ConcurrentHashMap<String, DataEntry> = ConcurrentHashMap<String, DataEntry>()
) : DataEntryApi {

  /**
   * Creates new data entry.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryCreatedEvent, metaData: Metadata) {

    val entryId = dataIdentityString(entryType = event.entryType, entryId = event.entryId)
    dataEntries[entryId] = event.toDataEntry()
    revisionSupport.updateRevision(entryId, RevisionValue.fromMetaData(metaData))
    logger.debug { "SIMPLE-VIEW-31: Business data entry created $event." }
    updateDataEntryQuery(entryId)
  }


  /**
   * Updates data entry.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryUpdatedEvent, metaData: Metadata) {
    logger.debug { "SIMPLE-VIEW-32: Business data entry updated $event" }
    val entryId = dataIdentityString(entryType = event.entryType, entryId = event.entryId)
    dataEntries[entryId] = event.toDataEntry(dataEntries[entryId])
    revisionSupport.updateRevision(entryId, RevisionValue.fromMetaData(metaData))
    updateDataEntryQuery(entryId)
  }

  /**
   * Deletes data entry.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryDeletedEvent, metaData: Metadata) {
    logger.debug { "SIMPLE-VIEW-33: Business data entry deleted $event" }
    val entryId = dataIdentityString(entryType = event.entryType, entryId = event.entryId)
    dataEntries.remove(entryId)
    revisionSupport.deleteRevision(entryId)
  }

  /**
   * Anonymized data entry.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryAnonymizedEvent, metaData: Metadata) {
    logger.debug { "SIMPLE-VIEW-34: Business data entry anonymized $event" }
    val entryId = dataIdentityString(entryType = event.entryType, entryId = event.entryId)
    dataEntries[entryId]?.let {
      dataEntries[entryId] = event.toDataEntry(it)
      revisionSupport.updateRevision(entryId, RevisionValue.fromMetaData(metaData))
      updateDataEntryQuery(entryId)
    }

  }

  /**
   * Retrieves a list of all data entries of given entry type (and optional id).
   */
  @QueryHandler
  override fun query(query: DataEntriesQuery, metaData: Metadata): QueryResponseMessage {
    val predicate = createDataEntryPredicates(toCriteria(query.filters))
    val filtered = dataEntries.values.filter { filterByPredicate(it, predicate) }
    val comparator = dataComparator(query.sort)
    val sorted = if (comparator != null) {
      filtered.sortedWith(comparator)
    } else {
      filtered
    }
    return QueryResponseMessages.asQueryResponseMessage(
      payload = DataEntriesQueryResult(elements = sorted).slice(query = query),
      metaData = revisionSupport.getRevisionMax(sorted.map { it.identity }).toMetaData()
    )
  }

  /**
   * Retrieves a data entry of given entry type and id.
   */
  @QueryHandler
  override fun query(query: DataEntryForIdentityQuery, metaData: Metadata): QueryResponseMessage {
    val filtered = dataEntries.values.firstOrNull { query.applyFilter(it) }
    return if (filtered != null) {
      QueryResponseMessages.asQueryResponseMessage(
        payload = filtered,
        metaData = filtered.let { revisionSupport.getRevisionMax(listOf(it.identity)).toMetaData() }
      )
    } else {
      QueryResponseMessages.asQueryResponseMessage<DataEntry>(
        payload = null,
        metaData = Metadata.emptyInstance()
      )
    }
  }


  /**
   * Retrieves a list of all data entries of given entry type (and optional id).
   */
  @QueryHandler
  override fun query(query: DataEntriesForDataEntryTypeQuery, metaData: Metadata): QueryResponseMessage {
    val filtered = dataEntries.values.filter { query.applyFilter(it) }
    return QueryResponseMessages.asQueryResponseMessage(
      payload = DataEntriesQueryResult(elements = filtered),
      metaData = revisionSupport.getRevisionMax(filtered.map { it.identity }).toMetaData()
    )
  }

  /**
   * Retrieves a list of all data entries visible for current user matching the filter.
   */
  @QueryHandler
  override fun query(query: DataEntriesForUserQuery, metaData: Metadata): QueryResponseMessage {

    val predicate = createDataEntryPredicates(toCriteria(query.filters))
    val filtered = dataEntries.values
      .filter { query.applyFilter(it) }
      .filter { filterByPredicate(it, predicate) }
      .toList()

    val comparator = dataComparator(query.sort)

    val sorted = if (comparator != null) {
      filtered.sortedWith(comparator)
    } else {
      filtered
    }

    return QueryResponseMessages.asQueryResponseMessage(
      payload = DataEntriesQueryResult(elements = sorted).slice(query = query),
      metaData = revisionSupport.getRevisionMax(sorted.map { it.identity }).toMetaData()
    )
  }


  /**
   * Updates query for provided data entry identity.
   * @param identity id of the data entry.
   */
  private fun updateDataEntryQuery(identity: String) {
    val revisionValue = revisionSupport.getRevisionMax(setOf(identity))
    logger.debug { "SIMPLE-VIEW-33: Updating query with new element $identity with revision $revisionValue" }

    val entry = dataEntries.getValue(identity)
    queryUpdateEmitter.emit(
      DataEntriesForUserQuery::class.java,
      { query -> query.applyFilter(entry) },
      QueryResponseMessages.asSubscriptionUpdateMessage(
        payload = DataEntriesQueryResult(elements = listOf(entry)),
        metaData = revisionValue.toMetaData()
      )
    )

    queryUpdateEmitter.emit(
      DataEntryForIdentityQuery::class.java,
      { query -> query.applyFilter(entry) },
      QueryResponseMessages.asSubscriptionUpdateMessage(
        payload = entry,
        metaData = revisionValue.toMetaData()
      )
    )

    queryUpdateEmitter.emit(
      DataEntriesForDataEntryTypeQuery::class.java,
      { query -> query.applyFilter(entry) },
      QueryResponseMessages.asSubscriptionUpdateMessage(
        payload = DataEntriesQueryResult(elements = listOf(entry)),
        metaData = revisionValue.toMetaData()
      )
    )

    queryUpdateEmitter.emit(
      DataEntriesQuery::class.java,
      { query -> query.applyFilter(entry) },
      QueryResponseMessages.asSubscriptionUpdateMessage(
        payload = DataEntriesQueryResult(elements = listOf(entry)),
        metaData = revisionValue.toMetaData()
      )
    )
  }

  /**
   * Read-only stored data.
   */
  fun getDataEntries(): Map<String, DataEntry> = dataEntries.toMap()
}
