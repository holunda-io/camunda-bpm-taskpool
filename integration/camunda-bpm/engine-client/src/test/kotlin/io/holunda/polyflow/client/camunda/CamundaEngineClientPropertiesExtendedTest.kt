package io.holunda.polyflow.client.camunda

import com.thoughtworks.xstream.XStream
import com.thoughtworks.xstream.security.AnyTypePermission
import org.assertj.core.api.Assertions
import org.axonframework.messaging.commandhandling.CommandBus
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.EventSink
import org.axonframework.messaging.queryhandling.QueryBus
import org.axonframework.conversion.Serializer
import org.axonframework.conversion.xml.XStreamSerializer
import org.axonframework.extension.springboot.autoconfig.MetricsAutoConfiguration
import org.camunda.bpm.engine.RuntimeService
import org.camunda.bpm.engine.TaskService
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.autoconfigure.AutoConfigureBefore
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean

class CamundaEngineClientPropertiesExtendedTest {

  private val contextRunner = ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(TestMockConfiguration::class.java))
    .withUserConfiguration(
      CamundaEngineClientAutoConfiguration::class.java
    )

  @Test
  fun testMinimal() {
    contextRunner
      .withPropertyValues(
        "camunda.bpm.enabled=false",
        "axon.axonserver.enabled=false",
        "spring.application.name=my-test-application"
      ).run {

        Assertions.assertThat(it.getBean(CamundaEngineClientProperties::class.java)).isNotNull
        val props: CamundaEngineClientProperties = it.getBean(CamundaEngineClientProperties::class.java)

        Assertions.assertThat(props.applicationName).isEqualTo("my-test-application")
      }
  }

  @Test
  fun testAllChanged() {
    contextRunner
      .withPropertyValues(
        "camunda.bpm.enabled=false",
        "axon.axonserver.enabled=false",
        "spring.application.name=my-test-application",
        "polyflow.integration.client.camunda.application-name=another-than-spring",
      ).run {

        Assertions.assertThat(it.getBean(CamundaEngineClientProperties::class.java)).isNotNull
        val props: CamundaEngineClientProperties = it.getBean(CamundaEngineClientProperties::class.java)

        Assertions.assertThat(props.applicationName).isEqualTo("another-than-spring")
      }
  }

  /**
   * Config class without configuration annotation not to confuse others.
   */
  @AutoConfigureBefore(MetricsAutoConfiguration::class)
  class TestMockConfiguration {

    // TODO(axon4to5): Replace this Serializer bean with a Converter. AF5 no longer has a Serializer. See docs/reference-guide/modules/migration/pages/paths/serializers.adoc
    @Bean
    fun eventSerializer(): Serializer = XStreamSerializer.builder().xStream(XStream().apply { addPermission(AnyTypePermission.ANY) }).build()

    @Bean
    fun eventBus(): EventSink = mock()

    @Bean
    fun commandBus(): CommandBus = mock()

    @Bean
    fun commandGateway(): CommandGateway = mock()

    @Bean
    fun queryBus(): QueryBus = mock()

    @Bean
    fun runtimeService(): RuntimeService = mock()

    @Bean
    fun taskService(): TaskService = mock()

  }

}
