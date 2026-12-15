package io.holunda.polyflow.taskpool.core.task

import io.holunda.camunda.taskpool.api.business.addCorrelation
import io.holunda.camunda.taskpool.api.business.newCorrelations
import io.holunda.camunda.taskpool.api.task.*
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer
import org.axonframework.test.fixture.AxonTestFixture
import org.camunda.bpm.engine.variable.Variables
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.*

/**
 * Checks assignment engine commands and eventing of it.
 */
class TaskAssignmentChangeTest {

  private val fixture: AxonTestFixture = AxonTestFixture.with(EventSourcingConfigurer.create().registerEntity(EventSourcedEntityModule.autodetected(String::class.java, TaskAggregate::class.java)))
  private val processReference = ProcessReference(
    definitionKey = "process_key",
    instanceId = "0815",
    executionId = "12345",
    definitionId = "76543",
    name = "My process",
    applicationName = "myExample"
  )

  private lateinit var now: Date
  private lateinit var createdEvent: TaskCreatedEngineEvent
  private lateinit var deletedEvent: TaskDeletedEngineEvent
  private lateinit var completedEvent: TaskCompletedEngineEvent

  @BeforeEach
  fun setUp() {
    now = Date()

    createdEvent = TaskCreatedEngineEvent(
      id = "4711",
      name = "Foo",
      createTime = now,
      owner = "kermit",
      taskDefinitionKey = "foo",
      formKey = "some",
      businessKey = "business123",
      sourceReference = processReference,
      candidateUsers = setOf("kermit"),
      candidateGroups = setOf("muppetshow"),
      assignee = null,
      priority = 51,
      description = "Funky task",
      payload = Variables.createVariables().putValueTyped("key", Variables.stringValue("value")),
      correlations = newCorrelations().addCorrelation("Request", "business123")
    )
    deletedEvent = TaskDeletedEngineEvent(
      id = "4711",
      name = "Foo",
      createTime = now,
      owner = "kermit",
      taskDefinitionKey = "foo",
      formKey = "some",
      businessKey = "business123",
      sourceReference = processReference,
      deleteReason = "Test delete"
    )
    completedEvent = TaskCompletedEngineEvent(
      id = "4711",
      name = "Foo",
      createTime = now,
      owner = "kermit",
      taskDefinitionKey = "foo",
      formKey = "some",
      businessKey = "business123",
      sourceReference = processReference
    )
  }

  @Test
  fun `should event added candidate group`() {
    fixture
      .given()
      .events(createdEvent)
      .`when`()
      .command(
        AddCandidateGroupsCommand(
          id = "4711",
          candidateGroups = setOf("nasa")
        )).then().events(
        TaskCandidateGroupChanged(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignmentUpdateType = CamundaTaskEventType.CANDIDATE_GROUP_ADD,
          groupId = "nasa"
        ))
  }

  @Test
  fun `should event added candidate user`() {
    fixture
      .given()
      .events(createdEvent)
      .`when`()
      .command(
        AddCandidateUsersCommand(
          id = "4711",
          candidateUsers = setOf("rocketman")
        )).then().events(
        TaskCandidateUserChanged(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignmentUpdateType = CamundaTaskEventType.CANDIDATE_USER_ADD,
          userId = "rocketman"
        ))
  }

  @Test
  fun `should event removed candidate group`() {
    fixture
      .given()
      .events(createdEvent)
      .`when`()
      .command(
        DeleteCandidateGroupsCommand(
          id = "4711",
          candidateGroups = setOf("muppetshow")
        )).then().events(
        TaskCandidateGroupChanged(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignmentUpdateType = CamundaTaskEventType.CANDIDATE_GROUP_DELETE,
          groupId = "muppetshow"
        ))
  }

  @Test
  fun `should event removed candidate user`() {
    fixture
      .given()
      .events(createdEvent)
      .`when`()
      .command(
        DeleteCandidateUsersCommand(
          id = "4711",
          candidateUsers = setOf("kermit")
        )).then().events(
        TaskCandidateUserChanged(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignmentUpdateType = CamundaTaskEventType.CANDIDATE_USER_DELETE,
          userId = "kermit"
        ))
  }

  @Test
  fun `should not event on completed task`() {
    fixture
      .given()
      .events(createdEvent, completedEvent)
      .`when`()
      .command(AddCandidateUsersCommand(
        id = "4711",
        candidateUsers = setOf("rocketman")
      )).then().noEvents()
    fixture
      .given()
      .events(createdEvent, completedEvent)
      .`when`()
      .command(DeleteCandidateUsersCommand(
        id = "4711",
        candidateUsers = setOf("kermit")
      )).then().noEvents()
    fixture
      .given()
      .events(createdEvent, completedEvent)
      .`when`()
      .command(DeleteCandidateGroupsCommand(
        id = "4711",
        candidateGroups = setOf("muppetshow")
      )).then().noEvents()
    fixture
      .given()
      .events(createdEvent, completedEvent)
      .`when`()
      .command(AddCandidateGroupsCommand(
        id = "4711",
        candidateGroups = setOf("nasa")
      )).then().noEvents()


  }

  @Test
  fun `should not event on deleted task`() {

    fixture
      .given()
      .events(createdEvent, deletedEvent)
      .`when`()
      .command(AddCandidateUsersCommand(
        id = "4711",
        candidateUsers = setOf("rocketman")
      )).then().noEvents()
    fixture
      .given()
      .events(createdEvent, deletedEvent)
      .`when`()
      .command(DeleteCandidateUsersCommand(
        id = "4711",
        candidateUsers = setOf("kermit")
      )).then().noEvents()
    fixture
      .given()
      .events(createdEvent, deletedEvent)
      .`when`()
      .command(DeleteCandidateGroupsCommand(
        id = "4711",
        candidateGroups = setOf("muppetshow")
      )).then().noEvents()
    fixture
      .given()
      .events(createdEvent, deletedEvent)
      .`when`()
      .command(AddCandidateGroupsCommand(
        id = "4711",
        candidateGroups = setOf("nasa")
      )).then().noEvents()

  }

}
