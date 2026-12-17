package io.holunda.polyflow.taskpool.sender.gateway

import io.github.oshai.kotlinlogging.KLogger

/**
 * Error handler, logging the error.
 */
open class LoggingTaskCommandErrorHandler(private val logger: KLogger) : CommandErrorHandler {

  override fun apply(commandMessage: Any, failure: Throwable) {
    logger.error(failure) { "SENDER-003: Sending command $commandMessage resulted in error" }
  }
}
