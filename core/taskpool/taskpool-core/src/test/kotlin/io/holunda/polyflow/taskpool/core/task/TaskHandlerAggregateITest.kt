package io.holunda.polyflow.taskpool.core.task

import io.holunda.camunda.taskpool.api.business.addCorrelation
import io.holunda.camunda.taskpool.api.business.newCorrelations
import io.holunda.camunda.taskpool.api.task.CreateTaskCommand
import io.holunda.camunda.taskpool.api.task.ProcessReference
import io.holunda.camunda.taskpool.api.task.TaskCreatedEngineEvent
import io.holunda.polyflow.taskpool.core.TestApplication
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.modelling.StateManager
import org.axonframework.eventsourcing.EventSourcingRepository
import org.axonframework.messaging.core.unitofwork.UnitOfWorkFactory
import io.holunda.camunda.taskpool.api.task.CompleteTaskCommand
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.eventhandling.EventBus
import org.axonframework.common.Registration
import java.util.concurrent.CompletableFuture
import org.camunda.bpm.engine.variable.Variables
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import java.time.Instant
import java.util.*

/**
 * This test makes sure that the task create handler behaves correctly:
 * - if task doesn't exist, create it and handle the create command
 * - if it does exist (e.g. we run populate), just handle the create command
 */
@SpringBootTest(classes = [TestApplication::class])
@ActiveProfiles("itest")
internal class TaskHandlerAggregateITest {

  @Autowired
  private lateinit var commandGateway: CommandGateway

  @Autowired
  private lateinit var eventBus: EventBus

  @Autowired
  private lateinit var stateManager: StateManager

  @Autowired
  private lateinit var unitOfWorkFactory: UnitOfWorkFactory

  private val receivedEvents: MutableList<EventMessage> = mutableListOf()
  private val processReference = ProcessReference(
    definitionKey = "process_key",
    instanceId = "0815",
    executionId = "12345",
    definitionId = "76543",
    name = "My process",
    applicationName = "myExample"
  )
  private val taskId = UUID.randomUUID().toString()
  private val now = Date.from(Instant.now())

  val createCommand = CreateTaskCommand(
    id = taskId,
    name = "Foo",
    createTime = now,
    owner = "kermit",
    taskDefinitionKey = "foo",
    formKey = "some",
    businessKey = "business123",
    sourceReference = processReference,
    candidateUsers = setOf("kermit", "gonzo"),
    candidateGroups = setOf("muppets"),
    assignee = "kermit",
    followUpDate = now,
    dueDate = now,
    priority = 51,
    description = "Funky task",
    payload = Variables.createVariables().putValueTyped("key", Variables.stringValue("value")),
    correlations = newCorrelations().addCorrelation("Request", "business123")
  )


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
  fun `should accept second create task command for the same task id`() {
    commandGateway.sendAndWait(createCommand)
    commandGateway.sendAndWait(createCommand.copy(description = "Changed value"))

    assertThat(receivedEvents.size).isEqualTo(2)
    assertThat((receivedEvents[1].payloadAs(Any::class.java) as TaskCreatedEngineEvent).description).isEqualTo("Changed value")
  }

  @Test
  fun `event store filter accepts missing tasks and rejects existing tasks and other commands`() {
    val filter = TaskAggregateEngineTaskCommandFilter(stateManager, unitOfWorkFactory)
    assertThat(filter.test(createCommand)).isTrue()
    commandGateway.sendAndWait(createCommand)
    assertThat(filter.test(createCommand)).isFalse()
    assertThat(filter.test(CompleteTaskCommand(taskId))).isFalse()
  }

  @Test
  fun `event store filter propagates storage failures`() {
    val failingStateManager: StateManager = mock()
    val repository: EventSourcingRepository<String, TaskAggregate> = mock()
    val failure = IllegalStateException("Event store unavailable")
    whenever(failingStateManager.repository(TaskAggregate::class.java, String::class.java)).thenReturn(repository)
    whenever(repository.load(eq(taskId), any())).thenReturn(CompletableFuture.failedFuture(failure))
    val filter = TaskAggregateEngineTaskCommandFilter(failingStateManager, unitOfWorkFactory)
    assertThatThrownBy { filter.test(createCommand) }.hasRootCause(failure)
  }

  @AfterEach
  fun clean() {
    receivedEvents.clear()
  }
}
