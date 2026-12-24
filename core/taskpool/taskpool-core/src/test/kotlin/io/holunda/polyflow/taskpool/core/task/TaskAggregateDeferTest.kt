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

class TaskAggregateDeferTest {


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

  @BeforeEach
  fun setUp() {
    now = Date()
  }


  @Test
  fun `should defer task`() {
    fixture
      .given()
      .events(
        TaskCreatedEngineEvent(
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
        ))
      .`when`()
      .command(
        DeferInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          followUpDate = now
        ))
      .then()
      .events(
        TaskDeferredEvent(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          followUpDate = now,
          formKey = "some"
        ))
  }

  @Test
  fun `should undefer task`() {
    fixture
      .given()
      .events(
        TaskCreatedEngineEvent(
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
        ),
        TaskDeferredEvent(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          followUpDate = now,
          formKey = "some"
        ))
      .`when`()
      .command(
        UndeferInteractionTaskCommand(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo"
        ))
      .then()
      .events(
        TaskUndeferredEvent(
          id = "4711",
          sourceReference = processReference,
          taskDefinitionKey = "foo",
          formKey = "some"))
  }


  @Test
  fun `should not undefer task if already deleted`() {
    fixture
      .given()
      .events(
        TaskCreatedEngineEvent(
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
        ),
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
        UndeferInteractionTaskCommand(
          id = "4711", sourceReference = processReference, taskDefinitionKey = "foo"
        )).then().noEvents()
  }

  @Test
  fun `should not undefer task if already completed`() {

    fixture
      .given()
      .events(
        TaskCreatedEngineEvent(
          id = "4711",
          name = "Foo",
          createTime = now,
          owner = "kermit",
          taskDefinitionKey = "foo",
          formKey = "some",
          businessKey = "business123",
          sourceReference = processReference,
          assignee = "kermit",
          candidateUsers = setOf("kermit", "gonzo"),
          candidateGroups = setOf("muppets"),
          priority = 51,
          description = "Funky task",
          payload = Variables.createVariables().putValueTyped("key", Variables.stringValue("value")),
          correlations = newCorrelations().addCorrelation("Request", "business123")
        ),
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
        UndeferInteractionTaskCommand(
          id = "4711", sourceReference = processReference, taskDefinitionKey = "foo"
        ))
      .then()
      .noEvents()
  }

  @Test
  fun `should not defer task if already deleted`() {
    fixture
      .given()
      .events(
        TaskCreatedEngineEvent(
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
        ),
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
        DeferInteractionTaskCommand(
          id = "4711", sourceReference = processReference, taskDefinitionKey = "foo", followUpDate = now
        )).then().noEvents()
  }

  @Test
  fun `should not defer task if already completed`() {

    fixture
      .given()
      .events(
        TaskCreatedEngineEvent(
          id = "4711",
          name = "Foo",
          createTime = now,
          owner = "kermit",
          taskDefinitionKey = "foo",
          formKey = "some",
          businessKey = "business123",
          sourceReference = processReference,
          assignee = "kermit",
          candidateUsers = setOf("kermit", "gonzo"),
          candidateGroups = setOf("muppets"),
          priority = 51,
          description = "Funky task",
          payload = Variables.createVariables().putValueTyped("key", Variables.stringValue("value")),
          correlations = newCorrelations().addCorrelation("Request", "business123")
        ),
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
        DeferInteractionTaskCommand(
          id = "4711", sourceReference = processReference, taskDefinitionKey = "foo", followUpDate = now
        ))
      .then()
      .noEvents()
  }
}
