package io.holunda.polyflow.view.jpa

import io.holunda.camunda.taskpool.api.process.instance.*
import io.holunda.camunda.taskpool.api.task.ProcessReference
import io.holunda.camunda.taskpool.api.task.SourceReference
import io.holunda.polyflow.view.ProcessInstanceState
import io.holunda.polyflow.view.jpa.itest.TestApplication
import io.holunda.polyflow.view.query.process.ProcessInstanceQueryResult
import io.holunda.polyflow.view.query.process.ProcessInstancesByStateQuery
import jakarta.transaction.Transactional
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import java.util.*

@SpringBootTest(
  classes = [TestApplication::class],
  properties = [
    "polyflow.view.jpa.stored-items=process-instance"
  ]
)
@ActiveProfiles("itest-tc-mariadb", "mock-query-emitter")
@Transactional
internal class JpaPolyflowViewServiceProcessInstanceITest {

  @Autowired
  lateinit var jpaPolyflowViewService: JpaPolyflowViewProcessInstanceService

  @Autowired
  lateinit var dbCleaner: DbCleaner

  private val instanceId = UUID.randomUUID().toString()
  private lateinit var source: SourceReference

  @BeforeEach
  fun `ingest events`() {

    source = ProcessReference(
      instanceId = instanceId,
      executionId = UUID.randomUUID().toString(),
      definitionId = "my-process-def-key:13",
      definitionKey = "my-process-def-key",
      name = "My process",
      applicationName = "test-application",
      tenantId = null
    )

    jpaPolyflowViewService.on(
      event = ProcessInstanceStartedEvent(
        processInstanceId = instanceId,
        businessKey = "businessKey",
        superInstanceId = null,
        startActivityId = "start",
        startUserId = "kermit",
        sourceReference = source
      ),
      queryUpdateEmitter = org.mockito.kotlin.mock()
    )

  }

  @AfterEach
  fun `cleanup projection`() {
    dbCleaner.cleanup()
  }

  @Test
  fun `should find process instance by state running`() {
    val result = jpaPolyflowViewService.query(
      ProcessInstancesByStateQuery(states = setOf(ProcessInstanceState.RUNNING))
    )
    assertThat(result.requiredPayload<ProcessInstanceQueryResult>()).isNotNull
    val response: ProcessInstanceQueryResult = result.requiredPayload<ProcessInstanceQueryResult>()
    assertThat(response.elements).isNotEmpty
    assertThat(response.elements[0].processInstanceId).isEqualTo(instanceId)
    assertThat(response.elements[0].state).isEqualTo(ProcessInstanceState.RUNNING)
    assertThat(response.elements[0].businessKey).isEqualTo("businessKey")
    assertThat(response.elements[0].superInstanceId).isNull()
    assertThat(response.elements[0].startActivityId).isEqualTo("start")
    assertThat(response.elements[0].startUserId).isEqualTo("kermit")
    assertThat(response.elements[0].sourceReference).isEqualTo(source)
    assertThat(response.elements[0].endActivityId).isNull()
    assertThat(response.elements[0].deleteReason).isNull()
  }

  @Test
  fun `should find process instance by state suspended`() {

    jpaPolyflowViewService.on(
      ProcessInstanceSuspendedEvent(
        processInstanceId = instanceId,
        sourceReference = source
      ),
      queryUpdateEmitter = org.mockito.kotlin.mock()
    )

    assertThat(
      jpaPolyflowViewService.query(
        ProcessInstancesByStateQuery(states = setOf(ProcessInstanceState.RUNNING))
      ).requiredPayload<ProcessInstanceQueryResult>().elements
    ).isEmpty()

    val result = jpaPolyflowViewService.query(
      ProcessInstancesByStateQuery(states = setOf(ProcessInstanceState.SUSPENDED))
    )
    assertThat(result.requiredPayload<ProcessInstanceQueryResult>()).isNotNull
    val response: ProcessInstanceQueryResult = result.requiredPayload<ProcessInstanceQueryResult>()
    assertThat(response.elements).isNotEmpty
    assertThat(response.elements[0].processInstanceId).isEqualTo(instanceId)
    assertThat(response.elements[0].state).isEqualTo(ProcessInstanceState.SUSPENDED)
    assertThat(response.elements[0].businessKey).isEqualTo("businessKey")
    assertThat(response.elements[0].superInstanceId).isNull()
    assertThat(response.elements[0].startActivityId).isEqualTo("start")
    assertThat(response.elements[0].startUserId).isEqualTo("kermit")
    assertThat(response.elements[0].sourceReference).isEqualTo(source)
    assertThat(response.elements[0].endActivityId).isNull()
    assertThat(response.elements[0].deleteReason).isNull()

    jpaPolyflowViewService.on(
      ProcessInstanceResumedEvent(
        processInstanceId = instanceId,
        sourceReference = source
      ),
      queryUpdateEmitter = org.mockito.kotlin.mock()
    )

    val runningAgain = jpaPolyflowViewService.query(
      ProcessInstancesByStateQuery(states = setOf(ProcessInstanceState.RUNNING))
    )
    assertThat(runningAgain.requiredPayload<ProcessInstanceQueryResult>()).isNotNull
    val responseRunning: ProcessInstanceQueryResult = runningAgain.requiredPayload<ProcessInstanceQueryResult>()
    assertThat(responseRunning.elements).isNotEmpty
    assertThat(responseRunning.elements[0].processInstanceId).isEqualTo(instanceId)
    assertThat(responseRunning.elements[0].state).isEqualTo(ProcessInstanceState.RUNNING)
    assertThat(responseRunning.elements[0].businessKey).isEqualTo("businessKey")
    assertThat(responseRunning.elements[0].superInstanceId).isNull()
    assertThat(responseRunning.elements[0].startActivityId).isEqualTo("start")
    assertThat(responseRunning.elements[0].startUserId).isEqualTo("kermit")
    assertThat(responseRunning.elements[0].sourceReference).isEqualTo(source)
    assertThat(responseRunning.elements[0].endActivityId).isNull()
    assertThat(responseRunning.elements[0].deleteReason).isNull()

  }


  @Test
  fun `should find process instance by state cancelled`() {

    jpaPolyflowViewService.on(
      ProcessInstanceCancelledEvent(
        processInstanceId = instanceId,
        sourceReference = source,
        businessKey = "new-key",
        deleteReason = "deleted",
        endActivityId = "intermediate"
      ),
      queryUpdateEmitter = org.mockito.kotlin.mock()
    )

    assertThat(
      jpaPolyflowViewService.query(
        ProcessInstancesByStateQuery(states = setOf(ProcessInstanceState.RUNNING))
      ).requiredPayload<ProcessInstanceQueryResult>().elements
    ).isEmpty()

    val result = jpaPolyflowViewService.query(
      ProcessInstancesByStateQuery(states = setOf(ProcessInstanceState.CANCELLED))
    )
    assertThat(result.requiredPayload<ProcessInstanceQueryResult>()).isNotNull
    val response: ProcessInstanceQueryResult = result.requiredPayload<ProcessInstanceQueryResult>()
    assertThat(response.elements).isNotEmpty
    assertThat(response.elements[0].processInstanceId).isEqualTo(instanceId)
    assertThat(response.elements[0].state).isEqualTo(ProcessInstanceState.CANCELLED)
    assertThat(response.elements[0].businessKey).isEqualTo("businessKey")
    assertThat(response.elements[0].superInstanceId).isNull()
    assertThat(response.elements[0].startActivityId).isEqualTo("start")
    assertThat(response.elements[0].startUserId).isEqualTo("kermit")
    assertThat(response.elements[0].sourceReference).isEqualTo(source)
    assertThat(response.elements[0].endActivityId).isEqualTo("intermediate")
    assertThat(response.elements[0].deleteReason).isEqualTo("deleted")
  }

  @Test
  fun `should find process instance by state deleted`() {

    jpaPolyflowViewService.on(
      ProcessInstanceEndedEvent(
        processInstanceId = instanceId,
        sourceReference = source,
        businessKey = "new-key",
        endActivityId = "end"
      ),
      queryUpdateEmitter = org.mockito.kotlin.mock()
    )

    val result = jpaPolyflowViewService.query(
      ProcessInstancesByStateQuery(states = setOf(ProcessInstanceState.FINISHED))
    )
    assertThat(result.requiredPayload<ProcessInstanceQueryResult>()).isNotNull
    val response: ProcessInstanceQueryResult = result.requiredPayload<ProcessInstanceQueryResult>()
    assertThat(response.elements).isNotEmpty
    assertThat(response.elements[0].processInstanceId).isEqualTo(instanceId)
    assertThat(response.elements[0].state).isEqualTo(ProcessInstanceState.FINISHED)
    assertThat(response.elements[0].businessKey).isEqualTo("businessKey")
    assertThat(response.elements[0].superInstanceId).isNull()
    assertThat(response.elements[0].startActivityId).isEqualTo("start")
    assertThat(response.elements[0].startUserId).isEqualTo("kermit")
    assertThat(response.elements[0].sourceReference).isEqualTo(source)
    assertThat(response.elements[0].endActivityId).isEqualTo("end")
    assertThat(response.elements[0].deleteReason).isNull()
  }

}
