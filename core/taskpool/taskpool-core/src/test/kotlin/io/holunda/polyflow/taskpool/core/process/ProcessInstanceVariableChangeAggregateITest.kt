package io.holunda.polyflow.taskpool.core.process

import io.holunda.camunda.taskpool.api.process.instance.ProcessInstanceStartedEvent
import io.holunda.camunda.taskpool.api.process.instance.StartProcessInstanceCommand
import io.holunda.camunda.taskpool.api.process.variable.*
import io.holunda.camunda.taskpool.api.task.ProcessReference
import io.holunda.polyflow.taskpool.core.TestApplication
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.eventhandling.EventBus
import org.axonframework.common.Registration
import java.util.concurrent.CompletableFuture
import org.camunda.bpm.engine.variable.Variables
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.junit.jupiter.SpringExtension
import java.util.*

/**
 * This test makes sure that the process variable update handler behaves correctly:
 * - if task doesn't exist, create it and handle the update command
 * - if it does exist just load and handle the update command
 */
@SpringBootTest(classes = [TestApplication::class])
@ActiveProfiles("itest")
class ProcessInstanceVariableChangeAggregateITest {

  @Autowired
  private lateinit var commandGateway: CommandGateway

  @Autowired
  private lateinit var eventBus: EventBus

  private val receivedEvents: MutableList<EventMessage> = mutableListOf()
  private lateinit var processReference: ProcessReference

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
    processReference = ProcessReference(
      definitionKey = "process_key",
      instanceId = UUID.randomUUID().toString(),
      executionId = "12345",
      definitionId = "76543",
      name = "My process",
      applicationName = "myExample"
    )
  }

  @Test
  fun `should accept update after create`() {

    val create = StartProcessInstanceCommand(
      processReference.instanceId,
      processReference,
      "businessKey-4711",
      "kermit",
      null,
      "start_event"
    )

    val update = ChangeProcessVariablesForExecutionCommand(
      sourceReference = processReference,
      variableChanges = listOf(
        ProcessVariableCreate(
          UUID.randomUUID().toString(),
          "var1",
          revision = 1,
          scopeActivityInstanceId = UUID.randomUUID().toString(),
          value = ObjectProcessVariableValue(Variables.createVariables().apply { putAll(mapOf("prop1" to "value1", "prop2" to 67)) })
        ),
        ProcessVariableCreate(
          UUID.randomUUID().toString(),
          "var2",
          revision = 89,
          scopeActivityInstanceId = UUID.randomUUID().toString(),
          value = PrimitiveProcessVariableValue(78)
        ),
        ProcessVariableUpdate(
          UUID.randomUUID().toString(),
          "var3",
          revision = 1,
          scopeActivityInstanceId = UUID.randomUUID().toString(),
          value = PrimitiveProcessVariableValue(78)
        )
      )
    )

    commandGateway.sendAndWait(create)
    commandGateway.sendAndWait(update)

    assertThat(receivedEvents.size).isEqualTo(2)
    assertThat(receivedEvents[0].payloadAs(Any::class.java)).isInstanceOf(ProcessInstanceStartedEvent::class.java)
    assertThat(receivedEvents[1].payloadAs(Any::class.java)).isInstanceOf(ProcessVariablesChangedEvent::class.java)
    assertThat((receivedEvents[1].payloadAs(Any::class.java) as ProcessVariablesChangedEvent).variableChanges).isEqualTo(update.variableChanges)
  }

  @Test
  fun `should accept update without create`() {

    val update = ChangeProcessVariablesForExecutionCommand(
      sourceReference = processReference,
      variableChanges = listOf(
        ProcessVariableCreate(
          UUID.randomUUID().toString(),
          "var1",
          revision = 1,
          scopeActivityInstanceId = UUID.randomUUID().toString(),
          value = ObjectProcessVariableValue(Variables.createVariables().apply { putAll(mapOf("prop1" to "value1", "prop2" to 67)) })
        ),
        ProcessVariableCreate(
          UUID.randomUUID().toString(),
          "var2",
          revision = 89,
          scopeActivityInstanceId = UUID.randomUUID().toString(),
          value = PrimitiveProcessVariableValue(78)
        ),
        ProcessVariableUpdate(
          UUID.randomUUID().toString(),
          "var3",
          revision = 1,
          scopeActivityInstanceId = UUID.randomUUID().toString(),
          value = PrimitiveProcessVariableValue(78)
        )
      )
    )

    commandGateway.sendAndWait(update)

    assertThat(receivedEvents.size).isEqualTo(1)
    assertThat(receivedEvents[0].payloadAs(Any::class.java)).isInstanceOf(ProcessVariablesChangedEvent::class.java)
    assertThat((receivedEvents[0].payloadAs(Any::class.java) as ProcessVariablesChangedEvent).variableChanges).isEqualTo(update.variableChanges)

  }

}
