package io.holunda.polyflow.client.camunda

import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.inmemory.InMemoryTokenStore
import org.camunda.bpm.engine.RuntimeService
import org.camunda.bpm.engine.TaskService
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.MOCK
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean

@SpringBootTest(classes = [CamundaEngineClientPropertiesTestApplication::class], webEnvironment = MOCK)
@ActiveProfiles("properties-itest")
@Import(CamundaEngineClientPropertiesITest.TokenStoreConfiguration::class)
class CamundaEngineClientPropertiesITest {

  @MockitoBean
  lateinit var runtimeService: RuntimeService

  @MockitoBean
  lateinit var taskService: TaskService

  @Autowired
  lateinit var props: CamundaEngineClientProperties

  @Test
  fun test_properties() {
    assertThat(props.applicationName).isEqualTo("Foo")
  }

  /**
   * Supplies processor infrastructure only when explicitly imported by this test.
   */
  class TokenStoreConfiguration {
    /**
     * Provides transient processor positions for the integration-test context.
     */
    @Bean
    fun tokenStore(): TokenStore = InMemoryTokenStore()
  }
}
