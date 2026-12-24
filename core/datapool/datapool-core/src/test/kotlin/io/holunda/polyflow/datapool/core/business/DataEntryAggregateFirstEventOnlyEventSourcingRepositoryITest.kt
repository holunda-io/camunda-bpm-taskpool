package io.holunda.polyflow.datapool.core.business

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.camunda.taskpool.api.business.*
import io.holunda.polyflow.datapool.core.itest.TestApplication
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.eventhandling.EventBus
import org.axonframework.common.Registration
import java.util.concurrent.CompletableFuture
import org.junit.jupiter.api.AfterEach
import org.camunda.bpm.engine.variable.Variables
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles

private val logger = KotlinLogging.logger {}

@SpringBootTest(classes = [TestApplication::class])
@ActiveProfiles("itest-first-event-only")
internal class DataEntryAggregateFirstEventOnlyEventSourcingRepositoryITest {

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
  fun `should create aggregate`() {

    val command = CreateOrUpdateDataEntryCommand(
      dataIdentity = dataIdentityString("dataType", "4711"),
      dataEntryChange = DataEntryChange(
        entryId = "4711",
        entryType = "dataType",
        type = "Type",
        applicationName = "itest-application",
        name = "Data entry name",
        correlations = newCorrelations(),
        payload = Variables.createVariables().putValueTyped("key", Variables.stringValue("value")),
        description = "Description of the data entry",
        state = ProcessingType.IN_PROGRESS.of("initial"),
        modification = Modification(log = "Created"),
        authorizationChanges = listOf(AuthorizationChange.addUser("kermit")),
        formKey = "app:form"
      )
    )
    logger.info { "-----------" }
    commandGateway.sendAndWait(command)
    logger.info { "-----------" }
    commandGateway.sendAndWait(
      command.copy(
        dataEntryChange = command.dataEntryChange.copy(
          modification = Modification(log = "Modified"),
          state = ProcessingType.IN_PROGRESS.of("in progress"),
          authorizationChanges = listOf()
        )
      )
    )
    logger.info { "-----------" }
    commandGateway.sendAndWait(
      command.copy(
        dataEntryChange = command.dataEntryChange.copy(
          modification = Modification(log = "Modified again"),
          state = ProcessingType.IN_PROGRESS.of("in progress"),
          authorizationChanges = listOf()
        )
      )
    )
    logger.info { "-----------" }
    commandGateway.sendAndWait(
      command.copy(
        dataEntryChange = command.dataEntryChange.copy(
          modification = Modification(log = "Modified again again"),
          state = ProcessingType.IN_PROGRESS.of("in progress"),
          authorizationChanges = listOf()
        )
      )
    )
    logger.info { "-----------" }

    assertThat(receivedEvents).hasSize(4)
  }
}
