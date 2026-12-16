package io.holunda.polyflow.datapool.sender.gateway

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.datapool.DataPoolSenderProperties
import org.axonframework.messaging.commandhandling.CommandMessage
import org.axonframework.messaging.commandhandling.GenericCommandMessage
import org.axonframework.messaging.commandhandling.GenericCommandResultMessage
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.core.Message
import org.axonframework.messaging.core.annotation.AnnotationMessageTypeResolver
import java.util.concurrent.CompletableFuture

/**
 * Sends commands sequentially through the Axon gateway when the sender is enabled.
 */
class AxonCommandListGateway(
  private val commandGateway: CommandGateway,
  private val senderProperties: DataPoolSenderProperties,
  private val commandSuccessHandler: CommandSuccessHandler,
  private val commandErrorHandler: CommandErrorHandler
) : CommandListGateway {

  private val logger = KotlinLogging.logger {}
  private val messageTypeResolver = AnnotationMessageTypeResolver()

  /**
   * Waits for each outcome before dispatching the next command, continuing after command failures.
   */
  override fun sendToGateway(commands: List<Any>) {
    if (!senderProperties.enabled) {
      commands.forEach { logger.debug { "SENDER-101: Sending command over gateway disabled by property. Would have sent command $it" } }
      return
    }
    if (commands.isEmpty()) return
    // Keep an immediate first-dispatch failure visible to the caller, including a surrounding transaction.
    commands.drop(1).fold(dispatch(commands.first())) { previous, command ->
      previous.thenCompose { dispatch(command) }
    }
  }

  private fun dispatch(command: Any): CompletableFuture<Unit> {
    val message = when (command) {
      is CommandMessage -> command
      is Message -> GenericCommandMessage(command)
      else -> GenericCommandMessage(messageTypeResolver.resolveOrThrow(command), command)
    }
    return commandGateway.send(message).resultMessage.handle { result, failure ->
      if (failure != null) {
        commandErrorHandler.apply(message, failure)
      } else {
        commandSuccessHandler.apply(message, GenericCommandResultMessage(result))
      }
    }
  }
}
