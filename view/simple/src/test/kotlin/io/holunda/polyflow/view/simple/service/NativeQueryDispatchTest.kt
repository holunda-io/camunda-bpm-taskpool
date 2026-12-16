package io.holunda.polyflow.view.simple.service

import io.holunda.camunda.taskpool.api.business.DataEntryCreatedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryUpdatedEvent
import io.holunda.polyflow.view.DataEntryQueryClient
import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.TaskQueryClient
import io.holunda.polyflow.view.query.RevisionQueryParameters
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.polyflow.view.query.data.DataEntriesQuery
import io.holunda.polyflow.view.query.task.TaskForIdQuery
import io.holunda.polyflow.view.query.task.TaskWithDataEntriesForIdQuery
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.core.configuration.MessagingConfigurer
import org.axonframework.messaging.core.MessageTypeResolver
import org.axonframework.common.configuration.Configuration
import org.axonframework.messaging.core.conversion.MessageConverter
import org.axonframework.messaging.core.unitofwork.UnitOfWorkFactory
import org.axonframework.messaging.queryhandling.QueryBus
import org.axonframework.messaging.queryhandling.SimpleQueryUpdateEmitter
import org.axonframework.messaging.queryhandling.configuration.QueryHandlingModule
import org.axonframework.messaging.queryhandling.gateway.QueryGateway
import org.junit.jupiter.api.Test

import java.util.concurrent.TimeUnit
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

internal class NativeQueryDispatchTest {

  @Test
  fun `native gateway waits for a projection update carrying the requested revision`() {
    val entries = ConcurrentHashMap<String, DataEntry>()
    val revisions = RevisionSupport()
    val service = SimpleDataEntryService(org.mockito.kotlin.mock(), revisions, entries)
    val configuration = MessagingConfigurer.create()
      .registerQueryHandlingModule(
        QueryHandlingModule.named("data-entry-queries").queryHandlers()
          .autodetectedQueryHandlingComponent { service }
      ).build()
    configuration.start()
    try {
      dispatchEvent(configuration, revisions, entries) {
        it.on(DataEntryCreatedEvent("invoice", "4711", "Invoice", "app", "initial"), RevisionValue(1).toMetaData())
      }
      val client = DataEntryQueryClient(configuration.getComponent(QueryGateway::class.java))
      val result = client.query(DataEntriesQuery(), RevisionQueryParameters(2, 5))
      assertThat(result).isNotDone
      dispatchEvent(configuration, revisions, entries) {
        it.on(DataEntryUpdatedEvent("invoice", "4711", "Invoice", "app", "updated"), RevisionValue(2).toMetaData())
      }
      assertThat(result.get(2, TimeUnit.SECONDS).elements.map { it.name }).containsExactly("updated")
    } finally {
      configuration.shutdown()
    }
  }

  @Test
  fun `native gateway returns empty task optionals without response-type wrappers`() {
    val service = SimpleTaskPoolService(org.mockito.kotlin.mock())
    val configuration = MessagingConfigurer.create()
      .registerQueryHandlingModule(
        QueryHandlingModule.named("task-queries").queryHandlers().autodetectedQueryHandlingComponent { service }
      ).build()
    configuration.start()
    try {
      val client = TaskQueryClient(configuration.getComponent(QueryGateway::class.java))
      assertThat(client.query(TaskForIdQuery("missing")).get(2, TimeUnit.SECONDS)).isEmpty
      assertThat(client.query(TaskWithDataEntriesForIdQuery("missing")).get(2, TimeUnit.SECONDS)).isEmpty
    } finally {
      configuration.shutdown()
    }
  }

  private fun dispatchEvent(
    configuration: Configuration,
    revisions: RevisionSupport,
    entries: ConcurrentHashMap<String, DataEntry>,
    action: (SimpleDataEntryService) -> Unit
  ) {
    configuration.getComponent(UnitOfWorkFactory::class.java).create("projection-update") { it }
      .executeWithResult<Unit> { context ->
        val emitter = SimpleQueryUpdateEmitter(
          configuration.getComponent(QueryBus::class.java),
          configuration.getComponent(MessageTypeResolver::class.java),
          configuration.getComponent(MessageConverter::class.java),
          context
        )
        action(SimpleDataEntryService(emitter, revisions, entries))
        CompletableFuture.completedFuture(Unit)
      }.get(2, TimeUnit.SECONDS)
  }
}
