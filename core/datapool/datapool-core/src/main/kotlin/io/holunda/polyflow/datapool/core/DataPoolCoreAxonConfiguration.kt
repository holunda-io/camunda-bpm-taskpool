package io.holunda.polyflow.datapool.core

import com.fasterxml.jackson.databind.ObjectMapper
import io.holunda.polyflow.bus.jackson.JsonAutoDetectAnyVisibility
import io.holunda.polyflow.datapool.core.business.CreateOrUpdateCommandHandler
import io.holunda.polyflow.datapool.core.business.DataEntryAggregate
// TODO(axon5-upcasters): Restore this registration with the compatible upcaster implementation.
// import io.holunda.polyflow.datapool.core.business.upcaster.DataEntryCreatedEventUpcaster
import io.holunda.polyflow.datapool.core.repository.FirstEventOnlyEventSourcingRepository
import org.axonframework.conversion.GeneralConverter
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule
import org.axonframework.eventsourcing.snapshot.store.SnapshotStore
import org.axonframework.eventsourcing.snapshot.inmemory.InMemorySnapshotStore
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import

/**
 * Configuration of polyflow data pool core axon setup.
 */
@Configuration
@Import(
  CreateOrUpdateCommandHandler::class,
  // DataEntryCreatedEventUpcaster::class
)
class DataPoolCoreAxonConfiguration {
  /**
   * Stores independent snapshot copies until the process stops.
   */
  @Bean
  @ConditionalOnMissingBean(SnapshotStore::class)
  fun dataEntrySnapshotStore(converter: GeneralConverter): SnapshotStore = InMemorySnapshotStore(converter)

  /**
   * Registers the data-entry entity with native snapshot and repository configuration.
   */
  @Bean
  fun dataEntryEntityModule(properties: DataPoolProperties): EventSourcedEntityModule<String, DataEntryAggregate> =
    DataEntryEntityModule(properties)

  /**
   * Setup object mapper with configuration required for Polyflow.
   * @param objectMapper Jackson object mapper to configure.
   */
  fun configureJackson(objectMapper: ObjectMapper) {
    objectMapper.configurePolyflowJacksonObjectMapperForDatapool()
  }
}

/**
 * Extension function for Jackson Object Mapper configuration.
 */
fun ObjectMapper.configurePolyflowJacksonObjectMapperForDatapool(): ObjectMapper {
  addMixIn(DataEntryAggregate::class.java, JsonAutoDetectAnyVisibility::class.java)
  return this
}

