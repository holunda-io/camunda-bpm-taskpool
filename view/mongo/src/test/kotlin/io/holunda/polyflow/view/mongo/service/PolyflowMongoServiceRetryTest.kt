package io.holunda.polyflow.view.mongo.service

import io.holunda.camunda.taskpool.api.task.ProcessReference
import io.holunda.camunda.taskpool.api.task.TaskAssignedEngineEvent
import io.holunda.polyflow.view.mongo.ChangeTrackingMode
import io.holunda.polyflow.view.mongo.MongoViewService
import io.holunda.polyflow.view.mongo.TaskPoolMongoViewProperties
import io.holunda.polyflow.view.mongo.task.ProcessReferenceDocument
import io.holunda.polyflow.view.mongo.task.TaskDocument
import io.holunda.polyflow.view.mongo.task.TaskRepository
import org.axonframework.messaging.core.Metadata
import org.junit.jupiter.api.Test
import org.mockito.kotlin.*
import reactor.core.publisher.Mono
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.*


class PolyflowMongoServiceRetryTest {
  private val taskRepository: TaskRepository = mock()

  private val mongoViewService: MongoViewService = MongoViewService(
    properties = TaskPoolMongoViewProperties(changeTrackingMode = ChangeTrackingMode.CHANGE_STREAM),
    taskRepository = taskRepository,
    dataEntryRepository = mock(),
    taskWithDataEntriesRepository = mock(),
    taskChangeTracker = mock(),
    dataEntryChangeTracker = mock(),
    queryUpdateEmitter = mock(),
    configuration = mock(),
    clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)
  )

  private val taskId = "some-id"

  private val processReference = ProcessReference("", "", "", "", "", "")

  @Test
  fun `retries updates if task is not yet present in database`() {
    val taskDocument = TaskDocument(taskId, ProcessReferenceDocument(processReference), "foo:bar")
    val results = ArrayDeque<Mono<TaskDocument>>(
      listOf(
        Mono.empty(),
        Mono.empty(),
        Mono.just(taskDocument)
      )
    )
    whenever(taskRepository.findNotDeletedById(taskId)).thenReturn(Mono.defer { results.poll() })
    whenever(taskRepository.save(any())).thenAnswer { Mono.just(it.getArgument<TaskDocument>(0)) }
    mongoViewService.on(TaskAssignedEngineEvent(taskId, processReference, "foo:bar"), Metadata.emptyInstance())
    verify(taskRepository).save(taskDocument)
  }

  @Test
  fun `stops retrying after five attempts`() {
    whenever(taskRepository.findNotDeletedById(taskId)).thenReturn(Mono.empty())
    mongoViewService.on(TaskAssignedEngineEvent(taskId, processReference, "foo:bar"), Metadata.emptyInstance())
    verify(taskRepository, never()).save(any())
  }
}
