package io.holunda.polyflow.view.simple

import io.holunda.polyflow.view.simple.service.SimpleDataEntryService
import io.holunda.polyflow.view.simple.service.SimpleServiceViewProcessingGroup
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.common.configuration.Configuration
import org.axonframework.extension.spring.config.EventProcessorDefinition
import org.axonframework.messaging.eventhandling.configuration.EventProcessorConfiguration
import org.axonframework.messaging.eventhandling.processing.streaming.StreamingEventProcessor
import org.axonframework.messaging.eventhandling.processing.streaming.pooled.PooledStreamingEventProcessorConfiguration
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.junit.jupiter.api.Test
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Optional
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal class SimpleViewProcessorTest {

  @Test
  fun `definition assigns only simple-view handlers and provides a dedicated token store`() {
    val definition = TaskPoolSimpleViewConfiguration().simpleViewEventProcessor()
    val handler = mock<EventProcessorDefinition.EventHandlerDescriptor>()
    whenever(handler.beanType()).thenReturn(SimpleDataEntryService::class.java)
    val unrelated = mock<EventProcessorDefinition.EventHandlerDescriptor>()
    whenever(unrelated.beanType()).thenReturn(String::class.java)
    assertThat(definition.name()).isEqualTo("in-mem-processor")
    assertThat(definition.matchesSelector(handler)).isTrue
    assertThat(definition.matchesSelector(unrelated)).isFalse

    val config = PooledStreamingEventProcessorConfiguration(EventProcessorConfiguration("in-mem-processor", mock()))
    val settings = definition.applySettings(config) as PooledStreamingEventProcessorConfiguration
    assertThat(settings.tokenStore()).isInstanceOf(InMemoryTokenStore::class.java)
  }

  @Test
  fun `restore waits for shutdown before resetting and restarting the named processor`() {
    val root = mock<Configuration>()
    val module = mock<Configuration>()
    val processor = mock<StreamingEventProcessor>()
    whenever(root.getModuleConfiguration("EventProcessor[in-mem-processor]")).thenReturn(Optional.of(module))
    whenever(module.getOptionalComponent(StreamingEventProcessor::class.java, "in-mem-processor")).thenReturn(Optional.of(processor))
    val stopped = CompletableFuture<Void>()
    val shutdownCalled = CountDownLatch(1)
    whenever(processor.shutdown()).thenAnswer { shutdownCalled.countDown(); stopped }
    whenever(processor.resetTokens()).thenReturn(CompletableFuture.completedFuture(null))
    whenever(processor.start()).thenReturn(CompletableFuture.completedFuture(null))

    val restore = CompletableFuture.runAsync { SimpleServiceViewProcessingGroup(root).restore() }
    assertThat(shutdownCalled.await(2, TimeUnit.SECONDS)).isTrue
    verify(processor, never()).resetTokens()
    stopped.complete(null)
    restore.get(2, TimeUnit.SECONDS)
    inOrder(processor) {
      verify(processor).shutdown()
      verify(processor).resetTokens()
      verify(processor).start()
    }
  }

  @Test
  fun `restore does not restart a processor whose reset failed`() {
    val root = mock<Configuration>()
    val module = mock<Configuration>()
    val processor = mock<StreamingEventProcessor>()
    whenever(root.getModuleConfiguration("EventProcessor[in-mem-processor]")).thenReturn(Optional.of(module))
    whenever(module.getOptionalComponent(StreamingEventProcessor::class.java, "in-mem-processor")).thenReturn(Optional.of(processor))
    whenever(processor.shutdown()).thenReturn(CompletableFuture.completedFuture(null))
    whenever(processor.resetTokens()).thenReturn(CompletableFuture.failedFuture(IllegalStateException("reset failed")))
    assertThatThrownBy { SimpleServiceViewProcessingGroup(root).restore() }.hasCauseInstanceOf(IllegalStateException::class.java)
    verify(processor, never()).start()
  }
}
