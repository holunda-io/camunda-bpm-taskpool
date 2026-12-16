package io.holunda.polyflow.view.query

import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.queryhandling.GenericQueryResponseMessage
import org.axonframework.messaging.queryhandling.GenericSubscriptionQueryUpdateMessage
import org.axonframework.messaging.queryhandling.QueryResponseMessage
import org.axonframework.messaging.queryhandling.SubscriptionQueryUpdateMessage

/**
 * Creates native Framework 5 query responses and updates with explicit payload types and metadata.
 */
object QueryResponseMessages {

  /**
   * Wraps a possibly absent result while preserving its declared payload type and metadata.
   */
  @JvmStatic
  inline fun <reified T : Any> asQueryResponseMessage(payload: T?, metaData: Metadata = Metadata.emptyInstance()): QueryResponseMessage =
    GenericQueryResponseMessage(MessageType(T::class.java), payload, T::class.java, metaData)

  /**
   * Wraps a subscription update with its declared payload type and metadata.
   */
  @JvmStatic
  inline fun <reified T : Any> asSubscriptionUpdateMessage(payload: T?, metaData: Metadata = Metadata.emptyInstance()): SubscriptionQueryUpdateMessage =
    GenericSubscriptionQueryUpdateMessage(MessageType(T::class.java), payload, T::class.java, metaData)
}
