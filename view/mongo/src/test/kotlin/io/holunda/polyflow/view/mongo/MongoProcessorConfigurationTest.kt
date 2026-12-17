package io.holunda.polyflow.view.mongo

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.extension.spring.config.EventProcessorDefinition
import org.axonframework.messaging.eventhandling.configuration.EventProcessorConfiguration
import org.axonframework.messaging.eventhandling.processing.streaming.pooled.PooledStreamingEventProcessorConfiguration
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

internal class MongoProcessorConfigurationTest {
  @Test
  fun `Mongo processor retains its name and uses only the supplied token store`() {
    val tokens: TokenStore = mock()
    val definition = TaskPoolMongoViewConfiguration().mongoViewEventProcessor(tokens)
    val handler: EventProcessorDefinition.EventHandlerDescriptor = mock()
    whenever(handler.beanType()).thenReturn(MongoViewService::class.java)
    val unrelated: EventProcessorDefinition.EventHandlerDescriptor = mock()
    whenever(unrelated.beanType()).thenReturn(String::class.java)
    assertThat(definition.name()).isEqualTo(MongoViewService.PROCESSING_GROUP)
    assertThat(definition.matchesSelector(handler)).isTrue
    assertThat(definition.matchesSelector(unrelated)).isFalse
    val processorConfiguration = PooledStreamingEventProcessorConfiguration(
      EventProcessorConfiguration(MongoViewService.PROCESSING_GROUP, mock())
    )
    val settings = definition.applySettings(processorConfiguration) as PooledStreamingEventProcessorConfiguration
    assertThat(settings.tokenStore()).isSameAs(tokens)
  }

  @Test
  fun `Mongo processor rejects a known in-memory token store`() {
    assertThatThrownBy { TaskPoolMongoViewConfiguration().mongoViewEventProcessor(InMemoryTokenStore()) }
      .isInstanceOf(IllegalArgumentException::class.java)
      .hasMessageContaining("durable 'mongoViewTokenStore'")
  }
}
