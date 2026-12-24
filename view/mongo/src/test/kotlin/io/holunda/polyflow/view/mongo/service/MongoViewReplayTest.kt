package io.holunda.polyflow.view.mongo.service

import io.holunda.polyflow.view.mongo.MongoViewService
import io.holunda.polyflow.view.mongo.TaskPoolMongoViewProperties
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.common.configuration.Configuration
import org.axonframework.messaging.eventhandling.processing.streaming.StreamingEventProcessor
import org.junit.jupiter.api.Test
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.util.Optional
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal class MongoViewReplayTest {
  @Test
  fun `replay waits for shutdown before resetting and restarting the original processor name`() {
    val root: Configuration = mock()
    val module: Configuration = mock()
    val processor: StreamingEventProcessor = mock()
    val name = MongoViewService.PROCESSING_GROUP
    whenever(root.getModuleConfiguration("EventProcessor[$name]")).thenReturn(Optional.of(module))
    whenever(module.getOptionalComponent(StreamingEventProcessor::class.java, name)).thenReturn(Optional.of(processor))
    val stopped = CompletableFuture<Void>()
    val shutdownCalled = CountDownLatch(1)
    whenever(processor.shutdown()).thenAnswer { shutdownCalled.countDown(); stopped }
    whenever(processor.resetTokens()).thenReturn(CompletableFuture.completedFuture(null))
    whenever(processor.start()).thenReturn(CompletableFuture.completedFuture(null))
    val replay = CompletableFuture.runAsync { service(root).restore() }
    assertThat(shutdownCalled.await(2, TimeUnit.SECONDS)).isTrue
    verify(processor, never()).resetTokens()
    stopped.complete(null)
    replay.get(2, TimeUnit.SECONDS)
    inOrder(processor) {
      verify(processor).shutdown()
      verify(processor).resetTokens()
      verify(processor).start()
    }
  }

  @Test
  fun `failed token reset prevents restart`() {
    val root: Configuration = mock()
    val module: Configuration = mock()
    val processor: StreamingEventProcessor = mock()
    val name = MongoViewService.PROCESSING_GROUP
    whenever(root.getModuleConfiguration("EventProcessor[$name]")).thenReturn(Optional.of(module))
    whenever(module.getOptionalComponent(StreamingEventProcessor::class.java, name)).thenReturn(Optional.of(processor))
    whenever(processor.shutdown()).thenReturn(CompletableFuture.completedFuture(null))
    whenever(processor.resetTokens()).thenReturn(CompletableFuture.failedFuture(IllegalStateException("reset failed")))
    assertThatThrownBy { service(root).restore() }.hasCauseInstanceOf(IllegalStateException::class.java)
    verify(processor, never()).start()
  }

  private fun service(configuration: Configuration) = MongoViewService(
    properties = TaskPoolMongoViewProperties(), taskRepository = mock(), dataEntryRepository = mock(),
    taskWithDataEntriesRepository = mock(), taskChangeTracker = null, dataEntryChangeTracker = null,
    queryUpdateEmitter = mock(), configuration = configuration, clock = Clock.systemUTC()
  )
}
