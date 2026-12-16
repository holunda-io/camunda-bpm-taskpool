package io.holunda.polyflow.view

import io.holunda.polyflow.view.query.QueryResponseMessages
import io.holunda.polyflow.view.query.RevisionQueryParameters
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.polyflow.view.query.data.DataEntriesQuery
import io.holunda.polyflow.view.query.data.DataEntriesQueryResult
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.messaging.core.Message
import org.axonframework.messaging.queryhandling.QueryResponseMessage
import org.axonframework.messaging.queryhandling.gateway.QueryGateway
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import reactor.core.publisher.Flux
import reactor.core.publisher.Sinks
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Function

internal class DataEntryQueryClientTest {
  private val query = DataEntriesQuery()
  private val result = DataEntriesQueryResult(emptyList())
  private var sentMessage: Message? = null

  @Test
  fun `queries without a requested revision use ordinary typed dispatch`() {
    val gateway = mock<QueryGateway>()
    whenever(gateway.query(query, DataEntriesQueryResult::class.java)).thenReturn(CompletableFuture.completedFuture(result))
    val client = DataEntryQueryClient(gateway)
    assertThat(client.query(query).join()).isSameAs(result)
    assertThat(client.query(query, RevisionQueryParameters.NOT_PRESENT).join()).isSameAs(result)
  }

  @Test
  fun `waits past stale responses and cancels after a sufficiently new update`() {
    val source = Sinks.many().unicast().onBackpressureBuffer<QueryResponseMessage>()
    val cancelled = AtomicBoolean()
    val gateway = subscriptionGateway(source.asFlux().doOnCancel { cancelled.set(true) })
    val future = DataEntryQueryClient(gateway).query(query, RevisionQueryParameters(3, 5))

    assertThat(sentMessage!!.payload()).isSameAs(query)
    assertThat(sentMessage!!.metadata()).containsEntry("projectionRevision", "3").containsEntry("queryTimeout", "5")
    source.tryEmitNext(response(1))
    assertThat(future).isNotDone
    source.tryEmitNext(response(3))
    assertThat(future.get(1, TimeUnit.SECONDS)).isSameAs(result)
    assertThat(cancelled).isTrue
  }

  @Test
  fun `accepts a sufficiently new initial result`() {
    val gateway = subscriptionGateway(Flux.just(response(4)))
    assertThat(DataEntryQueryClient(gateway).query(query, RevisionQueryParameters(3)).join()).isSameAs(result)
  }

  @Test
  fun `times out and cancels when the requested revision does not arrive`() {
    val cancelled = AtomicBoolean()
    val gateway = subscriptionGateway(Flux.never<QueryResponseMessage>().doOnCancel { cancelled.set(true) })
    val future = DataEntryQueryClient(gateway, Duration.ofMillis(20)).query(query, RevisionQueryParameters(3))
    assertThatThrownBy { future.get(2, TimeUnit.SECONDS) }.hasCauseInstanceOf(TimeoutException::class.java)
    assertThat(cancelled).isTrue
  }

  @Test
  fun `caller cancellation closes the subscription`() {
    val cancelled = AtomicBoolean()
    val gateway = subscriptionGateway(Flux.never<QueryResponseMessage>().doOnCancel { cancelled.set(true) })
    val future = DataEntryQueryClient(gateway).query(query, RevisionQueryParameters(3))
    future.cancel(true)
    assertThat(cancelled).isTrue
  }

  @Test
  fun `subscription failures propagate to the future`() {
    val failure = IllegalStateException("query failed")
    val gateway = subscriptionGateway(Flux.error(failure))
    assertThatThrownBy { DataEntryQueryClient(gateway).query(query, RevisionQueryParameters(3)).join() }.hasCause(failure)
  }

  private fun response(revision: Long): QueryResponseMessage =
    QueryResponseMessages.asQueryResponseMessage(result, RevisionValue(revision).toMetaData())

  private fun subscriptionGateway(responses: Flux<QueryResponseMessage>): QueryGateway {
    val gateway = mock<QueryGateway>()
    whenever(gateway.subscriptionQuery(any(), eq(DataEntriesQueryResult::class.java), any<Function<QueryResponseMessage, DataEntriesQueryResult>>()))
      .thenAnswer { invocation ->
        sentMessage = invocation.getArgument(0)
        val mapper = invocation.getArgument<Function<QueryResponseMessage, DataEntriesQueryResult>>(2)
        responses.mapNotNull { mapper.apply(it) }
      }
    return gateway
  }
}
