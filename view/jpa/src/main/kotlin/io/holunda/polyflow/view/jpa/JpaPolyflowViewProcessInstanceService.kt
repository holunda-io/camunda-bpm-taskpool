package io.holunda.polyflow.view.jpa

import io.github.oshai.kotlinlogging.KotlinLogging
import com.fasterxml.jackson.databind.ObjectMapper
import io.holunda.polyflow.view.query.QueryResponseMessages
import io.holunda.camunda.taskpool.api.process.instance.*
import io.holunda.polyflow.view.jpa.JpaPolyflowViewProcessInstanceService.Companion.PROCESSING_GROUP
import io.holunda.polyflow.view.jpa.process.*
import io.holunda.polyflow.view.jpa.process.ProcessInstanceRepository.Companion.hasStates
import io.holunda.polyflow.view.jpa.update.updateProcessInstanceQuery
import io.holunda.polyflow.view.query.process.ProcessInstanceApi
import io.holunda.polyflow.view.query.process.ProcessInstanceQueryResult
import io.holunda.polyflow.view.query.process.ProcessInstancesByStateQuery
import org.axonframework.messaging.core.annotation.Namespace
import org.axonframework.messaging.eventhandling.annotation.EventHandler
import org.axonframework.messaging.queryhandling.QueryResponseMessage
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.queryhandling.annotation.QueryHandler
import org.springframework.stereotype.Component

private val logger = KotlinLogging.logger {}

/**
 * Implementation of the Polyflow Process Instance View API using JPA to create the persistence model.
 */
@Component
@Namespace(PROCESSING_GROUP)
class JpaPolyflowViewProcessInstanceService(
  val processInstanceRepository: ProcessInstanceRepository,
  val polyflowJpaViewProperties: PolyflowJpaViewProperties,
  val objectMapper: ObjectMapper,
) : ProcessInstanceApi {

  /**
   * Processing group.
   */
  companion object {
    const val PROCESSING_GROUP = "io.holunda.polyflow.view.jpa.service.process.instance"
  }

  @QueryHandler
  override fun query(query: ProcessInstancesByStateQuery): QueryResponseMessage {
    return QueryResponseMessages.asQueryResponseMessage(
      payload = ProcessInstanceQueryResult(
        elements = processInstanceRepository.findAll(hasStates(query.states)).map { it.toProcessInstance(objectMapper) }
      )
    )
  }

  /**
   * New instance started.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: ProcessInstanceStartedEvent, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    val entity = processInstanceRepository.save(
      event.toEntity(objectMapper)
    )
    emitProcessInstanceUpdate(queryUpdateEmitter, entity)
  }

  /**
   * Instance cancelled.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: ProcessInstanceCancelledEvent, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    processInstanceRepository.findById(event.processInstanceId).ifPresent {
      val entity = processInstanceRepository.save(
        it.cancelInstance(event, objectMapper)
      )
      emitProcessInstanceUpdate(queryUpdateEmitter, entity)
    }
  }

  /**
   * Instance suspended.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: ProcessInstanceSuspendedEvent, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    processInstanceRepository.findById(event.processInstanceId).ifPresent {
      val entity = processInstanceRepository.save(
        it.suspendInstance(event, objectMapper)
      )
      emitProcessInstanceUpdate(queryUpdateEmitter, entity)
    }
  }

  /**
   * Instance resumed.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: ProcessInstanceResumedEvent, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    processInstanceRepository.findById(event.processInstanceId).ifPresent {
      val entity = processInstanceRepository.save(
        it.resumeInstance(event, objectMapper)
      )
      emitProcessInstanceUpdate(queryUpdateEmitter, entity)
    }
  }

  /**
   * Instance ended.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: ProcessInstanceEndedEvent, queryUpdateEmitter: QueryUpdateEmitter) {
    if (isDisabledByProperty()) return

    processInstanceRepository.findById(event.processInstanceId).ifPresent {
      val entity = processInstanceRepository.save(
        it.finishInstance(event, objectMapper)
      )
      emitProcessInstanceUpdate(queryUpdateEmitter, entity)
    }
  }

  private fun emitProcessInstanceUpdate(queryUpdateEmitter: QueryUpdateEmitter, entity: ProcessInstanceEntity) {
    queryUpdateEmitter.updateProcessInstanceQuery(entity.toProcessInstance(objectMapper))
  }

  private fun isDisabledByProperty(): Boolean {
    return (!polyflowJpaViewProperties.storedItems.contains(StoredItem.PROCESS_INSTANCE)).also {
      if (it) {
        logger.debug { "Process instance storage disabled by property." }
      }
    }
  }
}
