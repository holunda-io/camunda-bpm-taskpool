package io.holunda.polyflow.taskpool

import io.holunda.polyflow.datapool.sender.DataEntryCommandSender
import io.holunda.polyflow.taskpool.sender.task.EngineTaskCommandSender
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.camunda.bpm.spring.boot.starter.annotation.EnableProcessApplication
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Bean
import org.springframework.beans.factory.annotation.Autowired

@SpringBootTest
internal class TaskpoolStarterITest {

  @Test
  fun `starts taskpool engine support`(
    @Autowired dataEntrySender: DataEntryCommandSender,
    @Autowired engineTaskCommandSender: EngineTaskCommandSender
  ) {
    assertThat(dataEntrySender).isNotNull
    assertThat(engineTaskCommandSender).isNotNull
  }


  /**
   * Boots real engine-support components with an isolated command gateway.
   */
  @SpringBootApplication
  @EnableTaskpoolEngineSupport
  @EnableProcessApplication
  class TestApplication {

    /**
     * Supplies the gateway dependency for this configuration smoke test.
     */
    @Bean
    fun commandGateway(): CommandGateway = mock()
  }
}
