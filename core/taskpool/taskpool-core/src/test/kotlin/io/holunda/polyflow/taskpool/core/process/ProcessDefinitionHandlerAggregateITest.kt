package io.holunda.polyflow.taskpool.core.process

import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent
import io.holunda.camunda.taskpool.api.process.definition.RegisterProcessDefinitionCommand
import io.holunda.polyflow.taskpool.core.TestApplication
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.modelling.repository.EntityNotFoundException
import io.holunda.camunda.taskpool.api.process.definition.SuspendProcessDefinitionCommand
import io.holunda.camunda.taskpool.api.process.definition.ActivateProcessDefinitionCommand
import io.holunda.camunda.taskpool.api.process.definition.UnregisterProcessDefinitionCommand
import java.util.UUID
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.eventhandling.EventBus
import org.axonframework.common.Registration
import java.util.concurrent.CompletableFuture
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles

/**
 * This test makes sure that the process definition handler behaves correctly:
 * - if task doesn't exist, create it and handle the register command
 * - if it does exist (e.g. we run populate), just handle the create command
 */
@SpringBootTest(classes = [TestApplication::class])
@ActiveProfiles("itest")
class ProcessDefinitionHandlerAggregateITest {

  @Autowired
  private lateinit var commandGateway: CommandGateway

  @Autowired
  private lateinit var eventBus: EventBus

  private val receivedEvents: MutableList<EventMessage> = mutableListOf()

  private lateinit var registration: Registration

  @AfterEach
  fun unregisterHandler() {
    if (::registration.isInitialized) registration.cancel()
  }

  @BeforeEach
  fun registerHandler() {
    registration = eventBus.subscribe { messages, _ ->
      receivedEvents.addAll(messages)
      CompletableFuture.completedFuture(Unit)
    }
  }

  @Test
  fun `should accept second register command for the same process definition id`() {

    val version = 1
    val command = RegisterProcessDefinitionCommand(
      "id:${version}",
      "id",
      version,
      "my application",
      "my process",
      "MVP",
      "This is a very nice process",
      "startForm",
      true,
      setOf("kermit"),
      setOf("muppetshow")
    )


    commandGateway.sendAndWait(command)
    commandGateway.sendAndWait(command.copy(processName = "new name"))

    assertThat(receivedEvents.size).isEqualTo(2)
    assertThat((receivedEvents[1].payloadAs(Any::class.java) as ProcessDefinitionRegisteredEvent).processName).isEqualTo("new name")
  }

  @Test
  fun `definition lifecycle commands reject a missing definition`() {
    val id = UUID.randomUUID().toString()
    listOf(SuspendProcessDefinitionCommand(id), ActivateProcessDefinitionCommand(id), UnregisterProcessDefinitionCommand(id)).forEach { command ->
      assertThatThrownBy { commandGateway.sendAndWait(command) }.isInstanceOf(EntityNotFoundException::class.java)
    }
    assertThat(receivedEvents).isEmpty()
  }

}
