package io.holunda.camunda.taskpool.api.process.instance

import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.commandhandling.annotation.Command
import org.junit.jupiter.api.Test

internal class ProcessInstanceCommandVersionTest {

  @Test
  fun `lifecycle commands retain version and sequential routing identity`() {
    listOf(
      StartProcessInstanceCommand::class.java,
      FinishProcessInstanceCommand::class.java,
      CancelProcessInstanceCommand::class.java,
      SuspendProcessInstanceCommand::class.java,
      ResumeProcessInstanceCommand::class.java
    ).forEach { commandType ->
      val annotation = commandType.getAnnotation(Command::class.java)
      assertThat(annotation.version).isEqualTo("2")
      assertThat(annotation.routingKey).isEqualTo("processInstanceId")
    }
  }
}
