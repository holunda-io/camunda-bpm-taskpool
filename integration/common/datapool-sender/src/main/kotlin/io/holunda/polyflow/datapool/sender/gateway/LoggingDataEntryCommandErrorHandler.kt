package io.holunda.polyflow.datapool.sender.gateway

import io.github.oshai.kotlinlogging.KLogger

/**
 * Error handler, logging the error.
 */
open class LoggingDataEntryCommandErrorHandler(private val logger: KLogger) : CommandErrorHandler {

  override fun apply(commandMessage: Any, failure: Throwable) {
    logger.error(failure) { "${"SENDER-103: Sending command $commandMessage resulted in error"}" }
  }
}
