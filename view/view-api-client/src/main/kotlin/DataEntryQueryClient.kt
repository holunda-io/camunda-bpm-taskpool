package io.holunda.polyflow.view

import io.holunda.polyflow.view.query.RevisionQueryParameters
import io.holunda.polyflow.view.query.data.*
import org.axonframework.messaging.core.GenericMessage
import io.holunda.polyflow.view.query.RevisionValue
import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.queryhandling.QueryResponseMessage
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import java.time.Duration
import java.util.function.Function
import org.axonframework.messaging.queryhandling.gateway.QueryGateway

import java.util.concurrent.CompletableFuture

/**
 * Client encapsulating query types and revision-aware subscription queries.
 * @param queryGateway Framework 5 gateway used for queries and subscriptions.
 * @param defaultRevisionTimeout wait limit when a revision request supplies no explicit timeout.
 */
open class DataEntryQueryClient @JvmOverloads constructor(
  private val queryGateway: QueryGateway,
  private val defaultRevisionTimeout: Duration = Duration.ofSeconds(30)
) {

  /**
   * @see io.holunda.polyflow.view.query.data.DataEntryApi.query
   * @see io.holunda.polyflow.view.query.data.DataEntriesForUserQuery
   */
  fun query(query: DataEntriesForUserQuery, revisionParams: RevisionQueryParameters? = null): CompletableFuture<DataEntriesQueryResult> =
    queryWithRevision(query, DataEntriesQueryResult::class.java, revisionParams)

  /**
   * @see io.holunda.polyflow.view.query.data.DataEntryApi.query
   * @see io.holunda.polyflow.view.query.data.DataEntryForIdentityQuery
   */
  fun query(query: DataEntryForIdentityQuery, revisionParams: RevisionQueryParameters? = null): CompletableFuture<DataEntry> =
    queryWithRevision(query, DataEntry::class.java, revisionParams)

  /**
   * @see io.holunda.polyflow.view.query.data.DataEntryApi.query
   * @see io.holunda.polyflow.view.query.data.DataEntriesForDataEntryTypeQuery
   */
  fun query(query: DataEntriesForDataEntryTypeQuery, revisionParams: RevisionQueryParameters? = null): CompletableFuture<DataEntriesQueryResult> =
    queryWithRevision(query, DataEntriesQueryResult::class.java, revisionParams)

  /**
   * @see io.holunda.polyflow.view.query.data.DataEntryApi.query
   * @see io.holunda.polyflow.view.query.data.DataEntriesQuery
   */
  fun query(query: DataEntriesQuery, revisionParams: RevisionQueryParameters? = null): CompletableFuture<DataEntriesQueryResult> =
    queryWithRevision(query, DataEntriesQueryResult::class.java, revisionParams)

  private fun <R : Any> queryWithRevision(query: Any, responseType: Class<R>, revisionParams: RevisionQueryParameters?): CompletableFuture<R> {
    if (revisionParams == null || revisionParams == RevisionQueryParameters.NOT_PRESENT) {
      return queryGateway.query(query, responseType)
    }
    val message = GenericMessage(MessageType(query.javaClass), query, revisionParams.toMetaData().mapValues { requireNotNull(it.value) })
    val responses = queryGateway.subscriptionQuery(message, responseType, Function<QueryResponseMessage, R> { response ->
      if (RevisionValue.fromMetaData(response.metadata()).revision >= revisionParams.minimalRevision) {
        response.payloadAs(responseType)
      } else {
        null
      }
    })
    val timeout = revisionParams.timeout?.let(Duration::ofSeconds) ?: defaultRevisionTimeout
    return Flux.from(responses)
      .next()
      .switchIfEmpty(Mono.error(NoSuchElementException("Query subscription completed before the requested projection revision was available")))
      .timeout(timeout)
      .toFuture()
  }
}
