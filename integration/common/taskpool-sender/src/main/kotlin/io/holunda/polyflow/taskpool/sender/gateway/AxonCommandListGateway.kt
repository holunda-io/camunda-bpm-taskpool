package io.holunda.polyflow.taskpool.sender.gateway

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.taskpool.sender.SenderProperties
import org.axonframework.messaging.commandhandling.gateway.CommandGateway

private val logger = KotlinLogging.logger {}

/**
 * Sends  a list commands via AXON command gateway one-by-one, only if the sender property is enabled.
 */
class AxonCommandListGateway(
  private val commandGateway: CommandGateway,
  private val senderProperties: SenderProperties,
  private val commandSuccessHandler: CommandSuccessHandler,
  private val commandErrorHandler: CommandErrorHandler
) : CommandListGateway {

  /**
   * Sends data to gateway. Ignores any errors, but logs.
   */
  override fun sendToGateway(commands: List<Any>) {
    if (commands.isNotEmpty()) {

      val nextCommand = commands.first()
      val remainingCommands = commands.subList(1, commands.size)

      if (senderProperties.enabled) {
        commandGateway.send<Any, Any?>(nextCommand) { commandMessage, commandResultMessage ->
          if (commandResultMessage.isExceptional) {
            commandErrorHandler.apply(commandMessage, commandResultMessage)
          } else {
            commandSuccessHandler.apply(commandMessage, commandResultMessage)
          }
          sendToGateway(remainingCommands)
        }
      } else {
        logger.debug { "SENDER-001: Sending command over gateway disabled by property. Would have sent command $nextCommand" }
        sendToGateway(remainingCommands)
      }
    }
  }

}



