package io.holunda.polyflow.view.mongo

import com.tngtech.jgiven.integration.spring.EnableJGiven
import org.axonframework.common.configuration.Configuration as AxonConfiguration
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.TaskScheduler
import java.time.Clock


@Configuration
@EnableJGiven
class TaskPoolMongoTestContext {
  @Bean
  fun queryUpdateEmitter(): QueryUpdateEmitter = mock()

  @Bean
  fun eventProcessingConfiguration(): AxonConfiguration = mock()

  @Bean(TaskPoolMongoViewConfiguration.TOKEN_STORE)
  fun mongoViewTokenStore(): TokenStore = mock()

  @Bean
  fun taskScheduler() = mock<TaskScheduler>().apply {
    whenever(clock).thenReturn(Clock.systemUTC())
  }
}
