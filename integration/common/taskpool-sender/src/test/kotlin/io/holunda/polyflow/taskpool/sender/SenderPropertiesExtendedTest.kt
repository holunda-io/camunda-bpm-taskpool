package io.holunda.polyflow.taskpool.sender

import com.thoughtworks.xstream.XStream
import io.holunda.polyflow.bus.jackson.config.FallbackPayloadObjectMapperAutoConfiguration
import io.holunda.polyflow.taskpool.sender.gateway.CommandListGateway
import io.holunda.polyflow.taskpool.sender.task.EngineTaskCommandSender
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.EventSink
import org.axonframework.conversion.Serializer
import org.axonframework.conversion.xml.XStreamSerializer
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.boot.context.annotation.UserConfigurations
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean

class SenderPropertiesExtendedTest {

  private val contextRunner = ApplicationContextRunner()
    .withConfiguration(UserConfigurations.of(SenderConfiguration::class.java, FallbackPayloadObjectMapperAutoConfiguration::class.java))

  @Test
  fun testMinimal() {
    contextRunner
      .withUserConfiguration(TestMockConfiguration::class.java)
      .run {

        assertThat(it.getBean(SenderProperties::class.java)).isNotNull
        val props: SenderProperties = it.getBean(SenderProperties::class.java)

        assertThat(props.enabled).isTrue
        assertThat(props.processDefinition.enabled).isFalse
        assertThat(props.processDefinition.type).isEqualTo(SenderType.simple)
        assertThat(props.processInstance.enabled).isTrue
        assertThat(props.processInstance.type).isEqualTo(SenderType.simple)
        assertThat(props.processVariable.enabled).isTrue
        assertThat(props.processVariable.type).isEqualTo(SenderType.tx)
        assertThat(props.task.enabled).isTrue
        assertThat(props.task.type).isEqualTo(SenderType.tx)
        assertThat(props.task.sendWithinTransaction).isFalse
      }
  }

  @Test
  fun testAllChanged() {
    contextRunner
      .withUserConfiguration(TestMockConfiguration::class.java)
      .withUserConfiguration(AdditionalMockConfiguration::class.java)
      .withPropertyValues(
        "polyflow.integration.sender.enabled=false",
        "polyflow.integration.sender.process-definition.enabled=true",
        "polyflow.integration.sender.process-instance.enabled=false",
        "polyflow.integration.sender.process-variable.enabled=false",
        "polyflow.integration.sender.process-variable.type=simple",
        "polyflow.integration.sender.task.enabled=false",
        "polyflow.integration.sender.task.type=custom",
        "polyflow.integration.sender.task.send-within-transaction=true"
      ).run {

        assertThat(it.getBean(SenderProperties::class.java)).isNotNull
        val props: SenderProperties = it.getBean(SenderProperties::class.java)

        assertThat(props.enabled).isFalse

        assertThat(props.processDefinition.enabled).isTrue
        assertThat(props.processInstance.enabled).isFalse
        assertThat(props.processVariable.enabled).isFalse
        assertThat(props.processVariable.type).isEqualTo(SenderType.simple)
        assertThat(props.task.enabled).isFalse
        assertThat(props.task.type).isEqualTo(SenderType.custom)
        assertThat(props.task.sendWithinTransaction).isTrue

      }
  }


  /**
   * Config class without configuration annotation not to confuse others.
   */
  private class AdditionalMockConfiguration {
    @Bean
    fun engineTaskCommandSender(): EngineTaskCommandSender = mock(EngineTaskCommandSender::class.java)
  }

  /**
   * Config class without configuration annotation not to confuse others.
   */
  private class TestMockConfiguration {

    @Bean
    fun commandListGateway(): CommandListGateway = mock(CommandListGateway::class.java)

    // TODO(axon4to5): Replace this Serializer bean with a Converter. AF5 no longer has a Serializer. See docs/reference-guide/modules/migration/pages/paths/serializers.adoc
    @Bean
    fun eventSerializer(): Serializer = XStreamSerializer.builder().xStream(XStream()).build()

    @Bean
    fun eventBus(): EventSink = mock(EventSink::class.java)

    @Bean
    fun commandGateway(): CommandGateway = mock(CommandGateway::class.java)

  }

}
