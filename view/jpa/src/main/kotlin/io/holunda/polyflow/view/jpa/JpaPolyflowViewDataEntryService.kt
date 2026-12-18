package io.holunda.polyflow.view.jpa

import com.fasterxml.jackson.databind.ObjectMapper
import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.view.query.QueryResponseMessages
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.camunda.taskpool.api.business.DataEntryAnonymizedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryCreatedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryDeletedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryUpdatedEvent
import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.filter.Criterion
import io.holunda.polyflow.view.filter.toCriteria
import io.holunda.polyflow.view.jpa.JpaPolyflowViewDataEntryService.Companion.PROCESSING_GROUP
import io.holunda.polyflow.view.jpa.auth.AuthorizationPrincipal
import io.holunda.polyflow.view.jpa.auth.AuthorizationPrincipal.Companion.group
import io.holunda.polyflow.view.jpa.auth.AuthorizationPrincipal.Companion.user
import io.holunda.polyflow.view.jpa.data.*
import io.holunda.polyflow.view.jpa.data.DataEntryRepository.Companion.hasEntryId
import io.holunda.polyflow.view.jpa.data.DataEntryRepository.Companion.hasEntryType
import io.holunda.polyflow.view.jpa.data.DataEntryRepository.Companion.hasUserInvolvement
import io.holunda.polyflow.view.jpa.data.DataEntryRepository.Companion.isAuthorizedFor
import io.holunda.polyflow.view.jpa.update.updateDataEntryQuery
import io.holunda.polyflow.view.query.PageableSortableQuery
import io.holunda.polyflow.view.query.data.*
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.eventhandling.annotation.Timestamp
import org.axonframework.messaging.eventhandling.annotation.EventHandler
import org.axonframework.messaging.core.annotation.Namespace
import org.axonframework.messaging.queryhandling.QueryResponseMessage
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.queryhandling.annotation.QueryHandler
import org.springframework.data.domain.Page
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.time.Instant

private val logger = KotlinLogging.logger {}

/**
 * Implementation of the Polyflow Data Entry View API using JPA to create the persistence model.
 */
@Component
@Namespace(PROCESSING_GROUP)
class JpaPolyflowViewDataEntryService(
  val dataEntryRepository: DataEntryRepository,
  val objectMapper: ObjectMapper,
  val polyflowJpaViewProperties: PolyflowJpaViewProperties
) : DataEntryApi, DataEntryEventHandler {

  /**
   * Static constants.
   */
  companion object {
    const val PROCESSING_GROUP = "io.holunda.polyflow.view.jpa.service.data"
  }

  @QueryHandler
  override fun query(query: DataEntryForIdentityQuery, metaData: Metadata): QueryResponseMessage {
    val specification = composeAnd(listOf(hasEntryId(query.entryId), hasEntryType(query.entryType)))
    return dataEntryRepository.findOne(specification).map {
      QueryResponseMessages.asQueryResponseMessage<DataEntry>(
        payload = it.toDataEntry(objectMapper),
        metaData = RevisionValue(it.revision).toMetaData()
      )
    }.orElse(
      QueryResponseMessages.asQueryResponseMessage<DataEntry>(
        payload = null,
        metaData = Metadata.emptyInstance()
      )
    )
  }

  @QueryHandler
  override fun query(query: DataEntriesForDataEntryTypeQuery, metaData: Metadata): QueryResponseMessage {
    val specification = hasEntryType(query.entryType)
    val pageRequest = pageRequest(query.page, query.size, query.sort)
    val page = dataEntryRepository.findAll(specification, pageRequest)
    return constructDataEntryResponse(page)
  }

  @QueryHandler
  override fun query(query: DataEntriesForUserQuery, metaData: Metadata): QueryResponseMessage {

    val authorizedPrincipals: Set<AuthorizationPrincipal> = setOf(user(query.user.username)).plus(query.user.groups.map { group(it) })
    val criteria: List<Criterion> = toCriteria(query.filters)
    val specification = criteria.toDataEntrySpecification(polyflowJpaViewProperties.includeCorrelatedDataEntriesInDataEntryQueries)
    val pageRequest = pageRequest(query.page, query.size, query.sort)
    val userQuery = if (query.involvementsOnly) {
      isAuthorizedFor(authorizedPrincipals).and(hasUserInvolvement(query.user.username))
    } else { isAuthorizedFor(authorizedPrincipals)   }
    val page = dataEntryRepository.findAll(specification.and(userQuery), pageRequest)
    return constructDataEntryResponse(page)
  }

  @QueryHandler
  override fun query(query: DataEntriesQuery, metaData: Metadata): QueryResponseMessage {

    val criteria: List<Criterion> = toCriteria(query.filters)
    val specification = criteria.toDataEntrySpecification(polyflowJpaViewProperties.includeCorrelatedDataEntriesInDataEntryQueries)
    val pageRequest = pageRequest(query.page, query.size, query.sort)

    val page = dataEntryRepository.findAll(specification, pageRequest)
    return constructDataEntryResponse(page)
  }

  @Suppress("unused")
  @EventHandler
  override fun on(event: DataEntryCreatedEvent, metaData: Metadata, @Timestamp eventTimestamp: Instant, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    val savedEntity = dataEntryRepository.findByIdOrNull(DataEntryId(entryType = event.entryType, entryId = event.entryId))
    val entity = if (savedEntity == null || (savedEntity.versionTimestamp < eventTimestamp.toEpochMilli() || polyflowJpaViewProperties.processOutdatedEvents)) {
      /*
       * save the entity only if there is no newer entity in the database (possibly written by another instance of this service in HA setup)
       */
      dataEntryRepository.save(
        event.toEntity(
          objectMapper = objectMapper,
          eventTimestamp = eventTimestamp,
          revisionValue = RevisionValue.fromMetaData(metaData),
          limit = polyflowJpaViewProperties.payloadAttributeLevelLimit,
          filters = polyflowJpaViewProperties.dataEntryJsonPathFilters(),
          payLoadAttributeColumnLength = polyflowJpaViewProperties.payloadAttributeColumnLength
        )
      ).apply {
        logger.debug { "JPA-VIEW-41: Business data entry created $event." }
      }
    } else {
      savedEntity
    }
    emitDataEntryUpdate(queryUpdateEmitter, entity)
  }

  @Suppress("unused")
  @EventHandler
  override fun on(event: DataEntryUpdatedEvent, metaData: Metadata, @Timestamp eventTimestamp: Instant, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    val savedEntity = dataEntryRepository.findByIdOrNull(DataEntryId(entryType = event.entryType, entryId = event.entryId))
    val entity = if (savedEntity == null || (savedEntity.versionTimestamp < eventTimestamp.toEpochMilli() || polyflowJpaViewProperties.processOutdatedEvents)) {
      /*
       * save the entity only if there is no newer entity in the database (possibly written by another instance of this service in HA setup)
       */
      dataEntryRepository.save(
        event.toEntity(
          objectMapper = objectMapper,
          eventTimestamp = eventTimestamp,
          revisionValue = RevisionValue.fromMetaData(metaData),
          oldEntry = savedEntity,
          limit = polyflowJpaViewProperties.payloadAttributeLevelLimit,
          filters = polyflowJpaViewProperties.dataEntryJsonPathFilters(),
          payLoadAttributeColumnLength = polyflowJpaViewProperties.payloadAttributeColumnLength
        )
      ).apply {
        logger.debug { "JPA-VIEW-42: Business data entry updated $event" }
      }
    } else {
      savedEntity
    }
    emitDataEntryUpdate(queryUpdateEmitter, entity)
  }

  @Suppress("unused")
  @EventHandler
  override fun on(event: DataEntryDeletedEvent, metaData: Metadata, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    val identity = DataEntryId(entryType = event.entryType, entryId = event.entryId)
    val existingEntity = dataEntryRepository.findByIdOrNull(identity)
    if (existingEntity != null) {
      dataEntryRepository.deleteById(identity)
      logger.debug { "JPA-VIEW-43: Business data entry deleted $event" }
    } else {
      logger.warn { "JPA-VIEW-44: Business data entry was already deleted. Ignored a duplicate event $event" }
    }
  }

  @Suppress("unused")
  @EventHandler
  override fun on(event: DataEntryAnonymizedEvent, metaData: Metadata, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    val savedEntity = dataEntryRepository.findByIdOrNull(DataEntryId(entryType = event.entryType, entryId = event.entryId))
    if (savedEntity != null) {
      val entity = dataEntryRepository.save(
        event.toEntity(
          revisionValue = RevisionValue.fromMetaData(metaData),
          oldEntry = savedEntity,
        )
      ).apply {
        logger.debug { "JPA-VIEW-45: Business data entry anonymized $event" }
      }
      emitDataEntryUpdate(queryUpdateEmitter, entity)
    }
  }

  /**
   * Constructs response message slicing it.
   */
  private fun constructDataEntryResponse(
    page: Page<DataEntryEntity>
  ): QueryResponseMessage {

    val payload = DataEntriesQueryResult(
      elements = page.map { it.toDataEntry(objectMapper) }.distinct().toList(),
      totalElementCount = page.totalElements.toInt()
    )

    return QueryResponseMessages.asQueryResponseMessage(
      payload = payload,
      metaData = getMaxRevision(page.toList().filter { dataEntryEntity ->
        payload.elements.map { dataEntry -> dataEntry.entryType to dataEntry.entryId }
          .contains(dataEntryEntity.dataEntryId.entryType to dataEntryEntity.dataEntryId.entryId)
      }.map { it.revision }).toMetaData()
    )
  }

  private fun getMaxRevision(elementRevisions: List<Long>): RevisionValue =
    elementRevisions.maxByOrNull { it }?.let { RevisionValue(it) } ?: RevisionValue.NO_REVISION

  private fun emitDataEntryUpdate(queryUpdateEmitter: QueryUpdateEmitter, entity: DataEntryEntity) {
    queryUpdateEmitter.updateDataEntryQuery(entity.toDataEntry(objectMapper), RevisionValue(entity.revision))
  }

  private fun reportMissingFeature(query: PageableSortableQuery) {
    if (query.sort.isEmpty()) {
      logger.warn { "Sorting is currently not supported, but the sort was requested: ${query.sort}, see https://github.com/holunda-io/camunda-bpm-taskpool/issues/701" }
    }
  }


  private fun isDisabledByProperty(): Boolean {
    return (!polyflowJpaViewProperties.storedItems.contains(StoredItem.DATA_ENTRY)).also {
      if (it) {
        logger.debug { "Data entry storage disabled by property." }
      }
    }
  }
}
