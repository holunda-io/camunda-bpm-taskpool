package io.holunda.polyflow.datapool.core

import io.holunda.camunda.taskpool.api.business.*
import io.holunda.polyflow.datapool.core.business.CreateOrUpdateCommandHandler
import io.holunda.polyflow.datapool.core.business.DataEntryAggregate
import io.holunda.polyflow.datapool.core.repository.FirstEventOnlyEventSourcingRepository
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.common.configuration.AxonConfiguration
import org.axonframework.conversion.jackson.JacksonConverter
import org.axonframework.eventsourcing.EventSourcingRepository
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer
import org.axonframework.eventsourcing.snapshot.inmemory.InMemorySnapshotStore
import org.axonframework.eventsourcing.snapshot.store.SnapshotStore
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.EventBus
import org.axonframework.modelling.StateManager
import org.axonframework.modelling.repository.EntityNotFoundException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import java.util.concurrent.CompletableFuture

internal class DataEntryRepositoryConfigurationTest {
  private lateinit var configuration: AxonConfiguration
  private val snapshots: SnapshotStore = spy(InMemorySnapshotStore(JacksonConverter()))

  @AfterEach
  fun stop() {
    if (::configuration.isInitialized) configuration.shutdown()
  }

  @ParameterizedTest
  @ValueSource(booleans = [false, true])
  fun `upsert creates once and keeps appending after repeated loads`(firstOnly: Boolean) {
    start(properties(firstOnly))
    val repository = configuration.getComponent(StateManager::class.java)
      .repository(DataEntryAggregate::class.java, String::class.java)
    if (firstOnly) assertThat(repository).isInstanceOf(FirstEventOnlyEventSourcingRepository::class.java)
    val events = mutableListOf<Any>()
    val registration = configuration.getComponent(EventBus::class.java).subscribe { messages, _ ->
      events.addAll(messages.map { requireNotNull(it.payloadAs(Any::class.java)) })
      CompletableFuture.completedFuture(Unit)
    }
    try {
      val gateway = configuration.getComponent(CommandGateway::class.java)
      repeat(4) { gateway.sendAndWait(upsert()) }
      assertThat(events).hasSize(4)
      assertThat(events.first()).isInstanceOf(DataEntryCreatedEvent::class.java)
      assertThat(events.drop(1)).allMatch { it is DataEntryUpdatedEvent }
      if (firstOnly) verify(snapshots, never()).store(any(), any(), any(), any())
    } finally {
      registration.cancel()
    }
  }

  @Test
  fun `direct creation returns the data identity and allows subsequent updates`() {
    start(DataPoolProperties())
    val gateway = configuration.getComponent(CommandGateway::class.java)
    val command = CreateDataEntryCommand(upsert().dataEntryChange)
    assertThat(gateway.sendAndWait(command)).isEqualTo(command.dataIdentity)
    gateway.sendAndWait(upsert())
  }

  @Test
  fun `standard repository snapshots at the configured threshold and preserves deleted state`() {
    start(DataPoolProperties(snapshotThreshold = 2, deletionStrategy = DeletionStrategyValue.strict))
    val gateway = configuration.getComponent(CommandGateway::class.java)
    gateway.sendAndWait(upsert())
    gateway.sendAndWait(upsert())
    verify(snapshots, never()).store(any(), any(), any(), any())
    gateway.sendAndWait(DeleteDataEntryCommand("4711", "invoice"))
    assertThatThrownBy { gateway.sendAndWait(upsert()) }.isInstanceOf(EntityNotFoundException::class.java)
    verify(snapshots, atLeastOnce()).store(any(), any(), any(), any())
  }

  @Test
  fun `first event only cannot enforce strict deletion`() {
    assertThatThrownBy { start(properties(true).copy(deletionStrategy = DeletionStrategyValue.strict)) }
      .hasMessageContaining("first-event-only repository requires lax deletion")
  }

  private fun properties(firstOnly: Boolean) = DataPoolProperties(
    eventSourcingRepositoryType = if (firstOnly) FirstEventOnlyEventSourcingRepository::class.java.name else EventSourcingRepository::class.java.name
  )

  private fun start(properties: DataPoolProperties) {
    val strategy = object : DeletionStrategy {
      override fun strictMode() = properties.deletionStrategy == DeletionStrategyValue.strict
    }
    configuration = EventSourcingConfigurer.create()
      .componentRegistry { registry ->
        registry.registerComponent(DeletionStrategy::class.java) { strategy }
        registry.registerComponent(SnapshotStore::class.java) { snapshots }
      }
      .registerEntity(DataPoolCoreAxonConfiguration().dataEntryEntityModule(properties))
      .registerCommandHandlingModule(
        CommandHandlingModule.named("data-entry-upsert").commandHandlers().autodetectedCommandHandlingComponent { c ->
          CreateOrUpdateCommandHandler(c.getComponent(StateManager::class.java), strategy)
        }
      ).build()
    configuration.start()
  }

  private fun upsert() = CreateOrUpdateDataEntryCommand(
    dataEntryChange = DataEntryChange(entryId = "4711", entryType = "invoice", type = "invoice", applicationName = "test", name = "Invoice")
  )
}
