package io.holunda.polyflow.taskpool.sender.gateway

import io.holunda.polyflow.taskpool.sender.SenderProperties
import io.holunda.camunda.taskpool.api.task.AssignTaskCommand
import io.holunda.camunda.taskpool.api.task.CreateTaskCommand
import io.holunda.camunda.taskpool.api.task.CompleteTaskCommand
import io.holunda.camunda.taskpool.api.task.ProcessReference
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.messaging.commandhandling.CommandMessage
import org.axonframework.messaging.commandhandling.GenericCommandMessage
import org.axonframework.messaging.commandhandling.GenericCommandResultMessage
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.commandhandling.gateway.FutureCommandResult
import org.axonframework.messaging.core.Message
import org.axonframework.messaging.core.MessageType
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.concurrent.CompletableFuture

internal class AxonCommandListGatewayTest {
  private val gateway: CommandGateway = mock()
  private val success: CommandSuccessHandler = mock()
  private val error: CommandErrorHandler = mock()

  @Test
  fun `dispatch waits for each result and continues after a failed command`() {
    val first = GenericCommandMessage(MessageType(CreateTaskCommand::class.java), CreateTaskCommand(
      id = "some-id", sourceReference = ProcessReference("instance", "execution", "definition", "key", "Process", "app"), taskDefinitionKey = "task"
    ))
    val second = GenericCommandMessage(MessageType(AssignTaskCommand::class.java), AssignTaskCommand(id = "some-id", assignee = "kermit"))
    val third = GenericCommandMessage(MessageType(CompleteTaskCommand::class.java), CompleteTaskCommand(id = "some-id"))
    val firstResult = CompletableFuture<Message>()
    val secondResult = CompletableFuture<Message>()
    val thirdResult = CompletableFuture<Message>()
    whenever(gateway.send(first)).thenReturn(FutureCommandResult(firstResult))
    whenever(gateway.send(second)).thenReturn(FutureCommandResult(secondResult))
    whenever(gateway.send(third)).thenReturn(FutureCommandResult(thirdResult))
    val sender = AxonCommandListGateway(gateway, SenderProperties(), success, error)

    sender.sendToGateway(listOf(first, second, third))
    verify(gateway, times(1)).send(any())
    verifyNoInteractions(success, error)

    val response = GenericCommandResultMessage(MessageType(String::class.java), "ok", mapOf("revision" to "7"))
    firstResult.complete(response)
    verify(gateway, times(2)).send(any())
    val failure = IllegalStateException("Rejected")
    secondResult.completeExceptionally(failure)
    verify(gateway, times(3)).send(any())
    thirdResult.complete(GenericCommandResultMessage(MessageType("empty.result"), null as Any?))

    val results = argumentCaptor<org.axonframework.messaging.commandhandling.CommandResultMessage>()
    verify(success).apply(org.mockito.kotlin.eq(first), results.capture())
    assertThat(results.firstValue.payloadAs(String::class.java)).isEqualTo("ok")
    assertThat(results.firstValue.identifier()).isEqualTo(response.identifier())
    assertThat(results.firstValue.metadata()["revision"]).isEqualTo("7")
    inOrder(gateway, success, error) {
      verify(gateway).send(first)
      verify(success).apply(org.mockito.kotlin.eq(first), any())
      verify(gateway).send(second)
      verify(error).apply(second, failure)
      verify(gateway).send(third)
      verify(success).apply(org.mockito.kotlin.eq(third), any())
    }
  }

  @Test
  fun `raw commands are wrapped before dispatch and the callback receives that same message`() {
    whenever(gateway.send(any())).thenReturn(FutureCommandResult(CompletableFuture.completedFuture(
      GenericCommandResultMessage(MessageType("empty.result"), null as Any?)
    )))
    AxonCommandListGateway(gateway, SenderProperties(), success, error).sendToGateway(listOf("command"))
    val message = argumentCaptor<CommandMessage>()
    verify(gateway).send(message.capture())
    assertThat(message.firstValue.payloadAs(String::class.java)).isEqualTo("command")
    verify(success).apply(org.mockito.kotlin.eq(message.firstValue), any())
    verifyNoInteractions(error)
  }

  @Test
  fun `immediate dispatch failure remains visible to the caller`() {
    val failure = IllegalStateException("Dispatch unavailable")
    whenever(gateway.send(any())).thenThrow(failure)
    val sender = AxonCommandListGateway(gateway, SenderProperties(), success, error)
    assertThatThrownBy { sender.sendToGateway(listOf("first", "second")) }.isSameAs(failure)
    verify(gateway, times(1)).send(any())
    verifyNoInteractions(success, error)
  }

  @Test
  fun `disabled and empty lists do not dispatch or invoke callbacks`() {
    AxonCommandListGateway(gateway, SenderProperties(enabled = false), success, error).sendToGateway(listOf("ignored"))
    AxonCommandListGateway(gateway, SenderProperties(), success, error).sendToGateway(emptyList())
    verifyNoInteractions(gateway, success, error)
  }
}
