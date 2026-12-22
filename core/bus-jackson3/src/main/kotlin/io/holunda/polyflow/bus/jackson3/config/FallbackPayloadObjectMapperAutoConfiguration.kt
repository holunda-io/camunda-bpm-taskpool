package io.holunda.polyflow.bus.jackson3.config

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.bus.jackson3.configurePolyflowJacksonObjectMapper
import io.toolisticon.spring.condition.ConditionalOnMissingQualifiedBean
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonMapperBuilder

private val logger = KotlinLogging.logger {}

/**
 * Provides a fallback Jackson 3 payload mapper when no qualified mapper is supplied by the application.
 */
class FallbackPayloadObjectMapperAutoConfiguration {

  /**
   * Bean qualifier shared with the Jackson 2 payload mapper; the mapper types are distinct.
   */
  companion object {
    const val PAYLOAD_OBJECT_MAPPER = "payloadObjectMapper"
  }

  /**
   * Creates the fallback mapper, discovering additional Jackson 3 modules before applying Polyflow mappings.
   */
  @Bean
  @Qualifier(PAYLOAD_OBJECT_MAPPER)
  @ConditionalOnMissingQualifiedBean(beanClass = ObjectMapper::class, qualifier = PAYLOAD_OBJECT_MAPPER)
  fun taskCollectorJsonMapper(): ObjectMapper = jacksonMapperBuilder()
    .findAndAddModules()
    .configurePolyflowJacksonObjectMapper()
    .build().also {
      logger.warn { "Fallback polyflow Jackson 3 objectMapper is used, consider to provide an object mapper bean with qualifier '$PAYLOAD_OBJECT_MAPPER'" }
    }
}
