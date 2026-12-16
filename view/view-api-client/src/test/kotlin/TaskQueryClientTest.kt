package io.holunda.polyflow.view

import io.holunda.polyflow.view.query.task.TaskForIdQuery
import io.holunda.polyflow.view.query.task.TaskWithDataEntriesForIdQuery
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.messaging.queryhandling.gateway.QueryGateway
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.concurrent.CompletableFuture

internal class TaskQueryClientTest {
  private val gateway = mock<QueryGateway>()
  private val client = TaskQueryClient(gateway)

  @Test
  fun `missing task responses become empty optionals`() {
    val task = TaskForIdQuery("missing")
    val withData = TaskWithDataEntriesForIdQuery("missing")
    whenever(gateway.query(task, Task::class.java)).thenReturn(CompletableFuture.completedFuture(null))
    whenever(gateway.query(withData, TaskWithDataEntries::class.java)).thenReturn(CompletableFuture.completedFuture(null))
    assertThat(client.query(task).join()).isEmpty
    assertThat(client.query(withData).join()).isEmpty
  }

  @Test
  fun `present task responses become populated optionals`() {
    val query = TaskForIdQuery("existing")
    val task = mock<Task>()
    whenever(gateway.query(query, Task::class.java)).thenReturn(CompletableFuture.completedFuture(task))
    assertThat(client.query(query).join()).containsSame(task)
  }

  @Test
  fun `query failures stay exceptional rather than becoming empty`() {
    val query = TaskForIdQuery("existing")
    val failure = IllegalStateException("query failed")
    whenever(gateway.query(query, Task::class.java)).thenReturn(CompletableFuture.failedFuture(failure))
    assertThatThrownBy { client.query(query).join() }.hasCause(failure)
  }
}
