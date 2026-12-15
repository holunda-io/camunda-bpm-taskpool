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

class TaskAggregateClaimTest {


  private val fixture: AxonTestFixture = AxonTestFixture.with(EventSourcingConfigurer.create().registerEntity(EventSourcedEntityModule.autodetected(String::class.java, TaskAggregate::class.java)))
  private lateinit var now: Date

  private val processReference = ProcessReference(
    definitionKey = "process_key",
    instanceId = "0815",
    executionId = "12345",
    definitionId = "76543",
    name = "My process",
    applicationName = "myExample"
  )

  private lateinit var unassigned: TaskCreatedEngineEvent
  private lateinit var assigned: TaskCreatedEngineEvent

  @BeforeEach
  fun setUp() {
    now = Date()

    unassigned = TaskCreatedEngineEvent(
      id = "4711",
      name = "Foo",
      createTime = now,
      owner = "kermit",
      taskDefinitionKey = "foo",
      formKey = "some",
      businessKey = "business123",
      sourceReference = processReference,
      candidateUsers = setOf("kermit", "gonzo"),
      candidateGroups = setOf("muppets"),
      assignee = null,
      priority = 51,
      description = "Funky task",
      payload = Variables.createVariables().putValueTyped("key", Variables.stringValue("value")),
      correlations = newCorrelations().addCorrelation("Request", "business123")
    )

    assigned = TaskCreatedEngineEvent(
      id = "4711",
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
      priority = 51,
      description = "Funky task",
      payload = Variables.createVariables().putValueTyped("key", Variables.stringValue("value")),
      correlations = newCorrelations().addCorrelation("Request", "business123")
    )
  }


  @Test
  fun `should claim unassigned task`() {
    fixture
      .given()
      .events(unassigned)
      .`when`()
      .command(
        ClaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignee = "piggy"
        )).then().events(
        TaskClaimedEvent(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignee = "piggy",
          formKey = "some"
        ))
  }

  @Test
  fun `should re-claim assigned task`() {
    fixture
      .given()
      .events(assigned)
      .`when`()
      .command(
        ClaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignee = "piggy"
        )).then().events(
        TaskUnclaimedEvent(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          formKey = "some"
        ),
        TaskClaimedEvent(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignee = "piggy",
          formKey = "some"
        ))
  }

  @Test
  fun `should note re-claim task assigned to the same assignee`() {
    fixture
      .given()
      .events(assigned)
      .`when`()
      .command(
        ClaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignee = "kermit"
        )).then().noEvents()
  }

  @Test
  fun `should un-claim assigned task`() {
    fixture
      .given()
      .events(assigned)
      .`when`()
      .command(
        UnclaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo"
        )).then().events(
        TaskUnclaimedEvent(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          formKey = "some"
        ))
  }

  @Test
  fun `should not un-claim unassigned task`() {
    fixture
      .given()
      .events(unassigned)
      .`when`()
      .command(
        UnclaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo"
        )).then().noEvents()
  }


  @Test
  fun `should not un-claim task if already deleted`() {
    fixture
      .given()
      .events(
        assigned,
        TaskDeletedEngineEvent(
          id = "4711",
          name = "Foo",
          createTime = now,
          owner = "kermit",
          taskDefinitionKey = "foo",
          formKey = "some",
          businessKey = "business123",
          sourceReference = processReference,
          deleteReason = "Test delete"
        ))
      .`when`()
      .command(
        UnclaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo"
        )).then().noEvents()
  }

  @Test
  fun `should not un-claim task if already completed`() {

    fixture
      .given()
      .events(
        assigned,
        TaskCompletedEngineEvent(
          id = "4711",
          name = "Foo",
          createTime = now,
          owner = "kermit",
          taskDefinitionKey = "foo",
          formKey = "some",
          businessKey = "business123",
          sourceReference = processReference
        ))
      .`when`()
      .command(
        UnclaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo"
        ))
      .then()
      .noEvents()
  }

  @Test
  fun `should not claim task if already deleted`() {
    fixture
      .given()
      .events(
        unassigned,
        TaskDeletedEngineEvent(
          id = "4711",
          name = "Foo",
          createTime = now,
          owner = "kermit",
          taskDefinitionKey = "foo",
          formKey = "some",
          businessKey = "business123",
          sourceReference = processReference,
          deleteReason = "Test delete"
        ))
      .`when`()
      .command(
        ClaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignee = "fozzy"
        )).then().noEvents()
  }

  @Test
  fun `should not claim task if already completed`() {

    fixture
      .given()
      .events(
        unassigned,
        TaskCompletedEngineEvent(
          id = "4711",
          name = "Foo",
          createTime = now,
          owner = "kermit",
          taskDefinitionKey = "foo",
          formKey = "some",
          businessKey = "business123",
          sourceReference = processReference
        ))
      .`when`()
      .command(
        ClaimInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          assignee = "fozzy"
        ))
      .then()
      .noEvents()
  }


}
