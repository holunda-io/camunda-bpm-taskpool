package io.holunda.polyflow.client.camunda

import org.assertj.core.api.Assertions
import org.axonframework.messaging.commandhandling.CommandBus
import org.axonframework.messaging.commandhandling.gateway.CommandGateway
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.axonframework.messaging.queryhandling.QueryBus
import org.camunda.bpm.engine.RuntimeService
import org.camunda.bpm.engine.TaskService
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.springframework.boot.autoconfigure.AutoConfigurations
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
  class TestMockConfiguration {

    /**
     * Provides transient tracking tokens for the property-test event processor.
     */
    @Bean
    fun tokenStore(): TokenStore = InMemoryTokenStore()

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
