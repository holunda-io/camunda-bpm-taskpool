package io.holunda.polyflow.view.mongo

import com.thoughtworks.xstream.XStream
import com.thoughtworks.xstream.security.AnyTypePermission
import com.tngtech.jgiven.integration.spring.EnableJGiven
import org.axonframework.common.configuration.EventProcessingConfiguration
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.conversion.Serializer
import org.axonframework.conversion.xml.XStreamSerializer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Qualifier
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
  fun eventProcessingConfiguration(): EventProcessingConfiguration = mock()

  // TODO(axon4to5): Replace this Serializer bean with a Converter. AF5 no longer has a Serializer. See docs/reference-guide/modules/migration/pages/paths/serializers.adoc
  @Bean
  @Qualifier("eventSerializer")
  fun myEventSerializer(): Serializer = XStreamSerializer.builder().xStream(XStream().apply { addPermission(AnyTypePermission.ANY) }).build()

  @Bean
  fun taskScheduler() = mock<TaskScheduler>().apply {
    whenever(clock).thenReturn(Clock.systemUTC())
  }
}
