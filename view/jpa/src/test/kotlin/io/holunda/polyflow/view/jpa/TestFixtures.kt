package io.holunda.polyflow.view.jpa

import io.holunda.camunda.taskpool.api.business.DataEntryAnonymizedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryCreatedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryDeletedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryUpdatedEvent
import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.jpa.data.DataEntryEventHandler
import io.holunda.polyflow.view.jpa.data.DataEntryRepository
import io.holunda.polyflow.view.jpa.process.ProcessDefinitionRepository
import io.holunda.polyflow.view.jpa.process.ProcessInstanceRepository
import io.holunda.polyflow.view.jpa.process.SourceReferenceEmbeddable
import io.holunda.polyflow.view.jpa.task.TaskEntity
import io.holunda.polyflow.view.jpa.task.TaskRepository
import io.holunda.polyflow.view.query.data.*
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.eventhandling.annotation.Timestamp
import org.axonframework.messaging.queryhandling.QueryResponseMessage
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.*

data class Pojo(
  val attribute1: String,
  val attribute2: Date
)


fun emptyTask() = TaskEntity(
  taskId = "id-4711",
  taskDefinitionKey = "task.def.0815",
  name = "task name",
  priority = 50,
  sourceReference = processReference(),
  payload = null
)

fun processReference() = SourceReferenceEmbeddable(
  instanceId = "instance-1283947",
  executionId = "execution-4568789",
  definitionId = "12313-12343-34244-23423:13",
  definitionKey = "12313-12343-34244-23423",
  name = "process",
  applicationName = "test-application",
  sourceType = "PROCESS"
)

@Component
@Transactional(propagation = Propagation.REQUIRES_NEW)
class DbCleaner(
  val dataEntryRepository: DataEntryRepository,
  val processDefinitionRepository: ProcessDefinitionRepository,
  val processInstanceRepository: ProcessInstanceRepository,
  val taskRepository: TaskRepository
) {

  fun cleanup() {
    dataEntryRepository.deleteAll()
    taskRepository.deleteAll()
    processDefinitionRepository.deleteAll()
    processInstanceRepository.deleteAll()
  }
}

@Component
@Transactional(propagation = Propagation.REQUIRES_NEW)
class JpaPolyflowViewServiceTxFacade(private val implementation: JpaPolyflowViewDataEntryService) : DataEntryApi, DataEntryEventHandler {

  override fun query(query: DataEntriesForDataEntryTypeQuery, metaData: Metadata): QueryResponseMessage =
    implementation.query(query = query, metaData = metaData)

  override fun query(query: DataEntryForIdentityQuery, metaData: Metadata): QueryResponseMessage =
    implementation.query(query = query, metaData = metaData)

  override fun query(query: DataEntriesForUserQuery, metaData: Metadata): QueryResponseMessage =
    implementation.query(query = query, metaData = metaData)

  override fun query(query: DataEntriesQuery, metaData: Metadata): QueryResponseMessage =
    implementation.query(query = query, metaData = metaData)

  override fun on(event: DataEntryCreatedEvent, metaData: Metadata, @Timestamp eventTimestamp: Instant, queryUpdateEmitter: QueryUpdateEmitter) = implementation.on(event = event, metaData = metaData, eventTimestamp, queryUpdateEmitter)

  override fun on(event: DataEntryUpdatedEvent, metaData: Metadata, @Timestamp eventTimestamp: Instant, queryUpdateEmitter: QueryUpdateEmitter) = implementation.on(event = event, metaData = metaData, eventTimestamp, queryUpdateEmitter)

  override fun on(event: DataEntryDeletedEvent, metaData: Metadata, queryUpdateEmitter: QueryUpdateEmitter) = implementation.on(event = event, metaData = metaData, queryUpdateEmitter = queryUpdateEmitter)

  override fun on(event: DataEntryAnonymizedEvent, metaData: Metadata, queryUpdateEmitter: QueryUpdateEmitter) = implementation.on(event = event, metaData = metaData, queryUpdateEmitter = queryUpdateEmitter)
}

/**
 * Reads a required native message payload using the contract expected by a test.
 */
internal inline fun <reified T : Any> org.axonframework.messaging.core.Message.requiredPayload(): T =
  requireNotNull(payloadAs(T::class.java))
