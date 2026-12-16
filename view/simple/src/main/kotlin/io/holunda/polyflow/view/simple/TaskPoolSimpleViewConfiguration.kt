package io.holunda.polyflow.view.simple

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.view.query.FilterQuery
import io.holunda.polyflow.view.query.QueryResult
import io.holunda.polyflow.view.simple.service.SimpleServiceViewProcessingGroup
import jakarta.annotation.PostConstruct
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.axonframework.extension.spring.config.EventHandlerSelector
import org.axonframework.extension.spring.config.EventProcessorDefinition
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.Configuration

private val logger = KotlinLogging.logger {}

/**
 * Configuration for in-memory polyflow view.
 */
@ComponentScan
@Configuration
class TaskPoolSimpleViewConfiguration {

  /**
   * Configures the in-memory (simple) view to use an in-memory token store, to make sure that the
   * token and the projection are stored in the same place.
   *
   * This is required to get independent from the globally configured token store (which is JPA, Mongo, or whatever).
   */
  @Bean
  fun simpleViewEventProcessor(): EventProcessorDefinition =
    EventProcessorDefinition.pooledStreaming(SimpleServiceViewProcessingGroup.PROCESSOR_NAME)
      .assigningHandlers(EventHandlerSelector.matchesNamespaceOnType(SimpleServiceViewProcessingGroup.PROCESSING_GROUP))
      .customized { it.tokenStore(InMemoryTokenStore()) }

  /**
   * Logs a little.
   */
  @PostConstruct
  fun info() {
    logger.info { "VIEW-SIMPLE-001: Initialized simple view" }
  }
}


/**
 * Update query if the element is reset in the map.
 * @param map containing elements
 * @param key a key of the updated element in the map
 * @param queryClazz class of the query to apply to.
 * @param [T] type of entry.
 * @param [Q] type of filter query, capable to filter relevant elements.
 */
fun <T : Any, Q : FilterQuery<T>> QueryUpdateEmitter.updateMapFilterQuery(map: Map<String, T>, key: String, queryClazz: Class<Q>) {
  if (map.contains(key)) {
    val entry = map.getValue(key)
    this.emit(queryClazz, { query -> query.applyFilter(entry) }, entry)
  }
}

/**
 * Update query if the element is reset in the map.
 * @param map containing elements
 * @param key a key of the updated element in the map
 * @param queryClazz class of the query to apply to.
 * @param queryResultFactory factory to produce the query result of of entry from the map.
 * @param [T] type of entry.
 * @param [Q] type of filter query, capable to filter relevant elements.
 * @param [QR] type of query result.
 */
fun <T : Any, Q : FilterQuery<T>, QR : QueryResult<T, QR>> QueryUpdateEmitter.updateMapFilterQuery(
  map: Map<String, T>,
  key: String,
  queryClazz: Class<Q>,
  queryResultFactory: (T) -> QR
) {
  if (map.contains(key)) {
    val entry = map.getValue(key)
    this.emit(queryClazz, { query -> query.applyFilter(entry) }, queryResultFactory.invoke(entry))
  }
}
