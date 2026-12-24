package io.holunda.polyflow.taskpool.core

import org.axonframework.eventsourcing.eventstore.EventStorageEngine
import org.axonframework.eventsourcing.eventstore.inmemory.InMemoryEventStorageEngine
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.annotation.Bean

/**
 * Taskpool integration test application using in-memory Axon storage.
 */
@SpringBootApplication
@EnablePolyflowTaskPool
@EntityScan(basePackageClasses = [TestApplication::class])
class TestApplication {
  /**
   * Stores test events in memory through the decorated storage-engine interface.
   */
  @Bean
  fun inMemoryEventStoreEngine(): EventStorageEngine = InMemoryEventStorageEngine()

  /**
   * Stores test processor positions in memory.
   */
  @Bean
  fun tokenStore(): TokenStore = InMemoryTokenStore()
}
