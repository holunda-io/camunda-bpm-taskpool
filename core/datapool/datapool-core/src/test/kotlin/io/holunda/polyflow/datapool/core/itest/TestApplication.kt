package io.holunda.polyflow.datapool.core.itest

import com.thoughtworks.xstream.XStream
import com.thoughtworks.xstream.security.AnyTypePermission
import io.holunda.polyflow.datapool.core.EnablePolyflowDataPool
import org.axonframework.messaging.eventhandling.deadletter.jpa.DeadLetterEntry
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.axonframework.eventsourcing.eventstore.inmemory.InMemoryEventStorageEngine
import org.axonframework.eventsourcing.eventstore.jpa.DomainEventEntry
import org.axonframework.modelling.saga.repository.inmemory.InMemorySagaStore
import org.axonframework.conversion.Serializer
import org.axonframework.conversion.xml.XStreamSerializer
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.annotation.Bean

@SpringBootApplication
@EnablePolyflowDataPool
@EntityScan(
  basePackageClasses = [TestApplication::class] // disable axon default scan
)
class TestApplication {
  // TODO(axon4to5): Replace this Serializer bean with a Converter. AF5 no longer has a Serializer. See docs/reference-guide/modules/migration/pages/paths/serializers.adoc
  @Bean
  @Qualifier("eventSerializer")
  fun myEventSerializerForProcess(): Serializer = XStreamSerializer.builder().xStream(XStream().apply { addPermission(AnyTypePermission.ANY) }).build()

  @Bean
  fun tokenStore() = InMemoryTokenStore()

  @Bean
  fun inMemoryStorageEngine() = InMemoryEventStorageEngine()

  @Bean
  fun sagaStore() = InMemorySagaStore()
}
