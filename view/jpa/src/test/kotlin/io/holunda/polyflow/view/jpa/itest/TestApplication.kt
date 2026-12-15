package io.holunda.polyflow.view.jpa.itest

import com.thoughtworks.xstream.XStream
import com.thoughtworks.xstream.security.AnyTypePermission
import org.axonframework.messaging.eventhandling.deadletter.jpa.DeadLetterEntry
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.TokenEntry
import org.axonframework.eventsourcing.eventstore.inmemory.InMemoryEventStorageEngine
import org.axonframework.eventsourcing.eventstore.jpa.DomainEventEntry
import org.axonframework.modelling.saga.repository.inmemory.InMemorySagaStore
import org.axonframework.conversion.Serializer
import org.axonframework.conversion.xml.XStreamSerializer
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.Import


@SpringBootApplication
@Import(ObjectMapperConfiguration::class)
@ComponentScan(basePackages = ["io.holunda.polyflow.view.jpa"])
@EntityScan(
  basePackageClasses = [TokenEntry::class, DeadLetterEntry::class]
)
class TestApplication {

  // TODO(axon4to5): Replace this Serializer bean with a Converter. AF5 no longer has a Serializer. See docs/reference-guide/modules/migration/pages/paths/serializers.adoc
  @Bean
  @Qualifier("eventSerializer")
  fun myEventSerializer(): Serializer = XStreamSerializer.builder().xStream(XStream().apply { addPermission(AnyTypePermission.ANY) }).build()

  @Bean
  fun sagaStore() = InMemorySagaStore()

  @Bean
  fun inMemoryEventStorageEngine() = InMemoryEventStorageEngine()
}
