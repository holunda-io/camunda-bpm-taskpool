package io.holunda.polyflow.view.mongo

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.view.mongo.task.TaskDocument
import jakarta.annotation.PostConstruct
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.extension.spring.config.EventHandlerSelector
import org.axonframework.extension.spring.config.EventProcessorDefinition
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.Configuration
import org.springframework.data.mongodb.core.convert.MappingMongoConverter
import org.springframework.data.mongodb.repository.config.EnableReactiveMongoRepositories
import java.time.Clock

private val logger = KotlinLogging.logger {}

/**
 * Main configuration of the Mongo-DB based view.
 */
@Configuration
@ComponentScan
@EnableReactiveMongoRepositories
@EnableConfigurationProperties(TaskPoolMongoViewProperties::class)
@EntityScan(basePackageClasses = [TaskDocument::class])
class TaskPoolMongoViewConfiguration {

  /**
   * Collection names.
   */
  companion object {
    /**
     * Token store for the Mongo processor; defaults to JPA and can be overridden by name.
     */
    const val TOKEN_STORE = "mongoViewTokenStore"

    const val COLLECTION_TOKENS = "tracking-tokens"
    const val COLLECTION_EVENTS = "domain-events"
    const val COLLECTION_SAGAS = "sagas"
    const val COLLECTION_SNAPSHOTS = "snapshots"
  }

  /**
   * Report initialization.
   */
  @PostConstruct
  fun info() {
    logger.info { "VIEW-MONGO-001: Initialized mongo view" }
  }

  /**
   * System clock runs on UTC by default.
   */
  @Bean
  @ConditionalOnMissingBean
  fun clock(): Clock = Clock.systemUTC()

  /**
   * Registers the Mongo projection processor using the selected named durable token store.
   */
  @Bean
  fun mongoViewEventProcessor(@Qualifier(TOKEN_STORE) tokenStore: TokenStore): EventProcessorDefinition {
    require(tokenStore !is InMemoryTokenStore) { "Mongo view requires a durable '$TOKEN_STORE' bean; InMemoryTokenStore is not supported." }
    return EventProcessorDefinition.pooledStreaming(MongoViewService.PROCESSING_GROUP)
      .assigningHandlers(EventHandlerSelector.matchesNamespaceOnType(MongoViewService.PROCESSING_GROUP))
      .customized { it.tokenStore(tokenStore) }
  }

  /**
   * Mongo Type Mapping.
   */
  @Autowired
  fun configureMongoTypeMapping(converter: MappingMongoConverter) {
    // replace "." with ":" (relevant for correlation)
    converter.setMapKeyDotReplacement(":")
  }
}
