package io.holunda.polyflow.view.jpa.itest

import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.TokenEntry
import org.axonframework.eventsourcing.eventstore.inmemory.InMemoryEventStorageEngine
import org.axonframework.eventsourcing.eventstore.EventStorageEngine
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.Import


/**
 * JPA view integration test application without legacy serializers or sagas.
 */
@SpringBootApplication
@Import(ObjectMapperConfiguration::class)
@ComponentScan(basePackages = ["io.holunda.polyflow.view.jpa"])
@EntityScan(
  basePackageClasses = [TokenEntry::class]
)
class TestApplication {

  /**
   * Isolates processor positions for this context's independent in-memory event stream.
   */
  @Bean
  fun tokenStore(): TokenStore = InMemoryTokenStore()


  /**
   * Stores test events in memory through the native storage-engine interface.
   */
  @Bean
  fun inMemoryEventStorageEngine(): EventStorageEngine = InMemoryEventStorageEngine()
}
