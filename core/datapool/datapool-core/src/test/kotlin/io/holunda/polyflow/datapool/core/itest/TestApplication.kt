package io.holunda.polyflow.datapool.core.itest

import io.holunda.polyflow.datapool.core.EnablePolyflowDataPool
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.axonframework.eventsourcing.eventstore.inmemory.InMemoryEventStorageEngine
import org.axonframework.eventsourcing.eventstore.EventStorageEngine
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.annotation.Bean

/**
 * In-memory Datapool integration test application.
 */
@SpringBootApplication
@EnablePolyflowDataPool
@EntityScan(basePackageClasses = [TestApplication::class])
class TestApplication {
  /**
   * Tracks processor progress in memory.
   */
  @Bean
  fun tokenStore() = InMemoryTokenStore()

  /**
   * Stores test events in memory.
   */
  @Bean
  fun inMemoryStorageEngine(): EventStorageEngine = InMemoryEventStorageEngine()
}
