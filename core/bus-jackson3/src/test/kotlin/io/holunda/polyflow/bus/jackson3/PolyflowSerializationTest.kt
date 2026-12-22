package io.holunda.polyflow.bus.jackson3

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.holunda.camunda.taskpool.api.business.AuthorizationChange
import io.holunda.camunda.taskpool.api.business.CreateDataEntryCommand
import io.holunda.camunda.taskpool.api.business.DataEntryChange
import io.holunda.camunda.taskpool.api.business.DataEntryState
import io.holunda.camunda.taskpool.api.business.Modification
import io.holunda.camunda.taskpool.api.business.ProcessingType
import io.holunda.camunda.taskpool.api.task.GenericReference
import io.holunda.camunda.taskpool.api.task.ProcessReference
import io.holunda.camunda.taskpool.api.task.SourceReference
import io.holunda.polyflow.bus.jackson.configurePolyflowJacksonObjectMapper as configureJackson2
import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.Task
import io.holunda.polyflow.view.filter.Criterion
import io.holunda.polyflow.view.query.process.variable.ProcessVariableFilter
import io.holunda.polyflow.view.query.process.variable.filter.ProcessVariableFilterExactlyOne
import org.assertj.core.api.Assertions.assertThat
import org.camunda.bpm.engine.variable.VariableMap
import org.camunda.bpm.engine.variable.Variables
import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonMapperBuilder
import tools.jackson.module.kotlin.readValue
import java.time.OffsetDateTime

internal class PolyflowSerializationTest {
  private val mapper = jacksonMapperBuilder().configurePolyflowJacksonObjectMapper().build()

  @Test
  fun `round trips abstract types with class discriminators`() {
    val source: SourceReference = ProcessReference("instance", "execution", "definition", "key", "name", "app", null)
    val authorization: AuthorizationChange = AuthorizationChange.addUser("kermit")
    val criterion: Criterion = Criterion.TaskCriterion("name", "Review")
    val filter: ProcessVariableFilter = ProcessVariableFilterExactlyOne("orderId")

    assertThat(mapper.readValue<SourceReference>(mapper.writeValueAsString(source))).isEqualTo(source)
    assertThat(mapper.readValue<AuthorizationChange>(mapper.writeValueAsString(authorization))).isEqualTo(authorization)
    assertThat(mapper.readValue<Criterion>(mapper.writeValueAsString(criterion))).isEqualTo(criterion)
    assertThat(mapper.readValue<ProcessVariableFilter>(mapper.writeValueAsString(filter))).isEqualTo(filter)
    assertThat(mapper.writeValueAsString(source)).contains("\"@class\":\"${source.javaClass.name}\"")
  }

  @Test
  fun `maps variable maps and data entry states to concrete implementations`() {
    val variables = Variables.putValue("orderId", "123")
    val state: DataEntryState = ProcessingType.IN_PROGRESS.of("review")

    assertThat(mapper.readValue<VariableMap>(mapper.writeValueAsString(variables))).isEqualTo(variables)
    assertThat(mapper.readValue<DataEntryState>(mapper.writeValueAsString(state))).isEqualTo(state)
  }

  @Test
  fun `round trips data entry commands including modification time and authorizations`() {
    val command = CreateDataEntryCommand(
      DataEntryChange(
        entryType = "order", entryId = "123", type = "Order", applicationName = "app", name = "Order 123",
        payload = Variables.putValue("orderId", "123"),
        state = ProcessingType.IN_PROGRESS.of("review"),
        modification = Modification(OffsetDateTime.parse("2026-01-02T03:04:05Z"), "kermit", "created"),
        authorizationChanges = listOf(AuthorizationChange.addUser("kermit"), AuthorizationChange.removeGroup("guests"))
      )
    )

    assertThat(mapper.readValue<CreateDataEntryCommand>(mapper.writeValueAsString(command))).isEqualTo(command)
  }

  @Test
  fun `round trips task and data entry views`() {
    val dataEntry = DataEntry(entryType = "order", entryId = "123", name = "Order", type = "Order", applicationName = "app",
      payload = Variables.putValue("key", "value"))
    val task = Task(id = "task", sourceReference = GenericReference("instance", "execution", "definition", "key", "name", "app", null),
      taskDefinitionKey = "review", payload = Variables.putValue("key", "value"))

    assertThat(mapper.readValue<DataEntry>(mapper.writeValueAsString(dataEntry))).isEqualTo(dataEntry)
    assertThat(mapper.readValue<Task>(mapper.writeValueAsString(task))).isEqualTo(task)
  }

  @Test
  fun `Java helper preserves custom builder settings`() {
    val configured = ObjectMapperConfigurationHelper.configurePolyflowJacksonObjectMapper(
      jacksonMapperBuilder().addMixIn(PrivatePayload::class.java, JsonAutoDetectAnyVisibility::class.java)
    ).build()

    assertThat(configured.writeValueAsString(PrivatePayload("value"))).contains("\"secret\":\"value\"")
    val state: DataEntryState = ProcessingType.IN_PROGRESS.of("review")
    assertThat(configured.readValue<DataEntryState>(configured.writeValueAsString(state))).isEqualTo(state)
  }

  @Test
  fun `reads Jackson 2 polymorphic JSON and produces JSON readable by Jackson 2`() {
    val jackson2 = jacksonObjectMapper().configureJackson2()
    val reference: SourceReference = ProcessReference("instance", "execution", "definition", "key", "name", "app", null)

    assertThat(mapper.readValue<SourceReference>(jackson2.writeValueAsString(reference))).isEqualTo(reference)
    assertThat(jackson2.readValue(mapper.writeValueAsString(reference), SourceReference::class.java)).isEqualTo(reference)
  }

  private class PrivatePayload(private val secret: String)
}
