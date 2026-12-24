package io.holunda.polyflow.view.simple.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.axonframework.common.configuration.Configuration
import org.axonframework.messaging.eventhandling.processing.streaming.StreamingEventProcessor
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

private val logger = KotlinLogging.logger {}

/**
 * Component responsible for offering replay functionality of the processor.
 */
@Component
class SimpleServiceViewProcessingGroup(
  private val configuration: Configuration
) {

  /**
   * Static constants.
   */
  companion object {
    /**
     * Namespace assigned to the simple-view event handlers.
     */
    const val PROCESSING_GROUP = "io.holunda.polyflow.view.simple"

    /**
     * Processor whose tokens share the projection's in-memory lifetime.
     */
    const val PROCESSOR_NAME = "in-mem-processor"
  }

  /**
   * Configure to run a event replay to fill the simple task view with events on start-up.
   */
  fun restore() {
    this.configuration
      .getModuleConfiguration("EventProcessor[$PROCESSOR_NAME]")
      .flatMap { it.getOptionalComponent(StreamingEventProcessor::class.java, PROCESSOR_NAME) }
      .ifPresent {
        logger.info { "VIEW-SIMPLE-002: Starting simple view event replay." }
        val processor = it
        processor.shutdown()
          .thenCompose { processor.resetTokens() }
          .thenCompose { processor.start() }
          .orTimeout(30, TimeUnit.SECONDS)
          .join()
      }
  }

}

