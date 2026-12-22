package io.holunda.polyflow.bus.jackson3.config

import io.holunda.camunda.taskpool.api.business.DataEntryState
import io.holunda.camunda.taskpool.api.business.ProcessingType
import io.holunda.polyflow.bus.jackson.config.FallbackPayloadObjectMapperAutoConfiguration as Jackson2Fallback
import io.holunda.polyflow.bus.jackson3.config.FallbackPayloadObjectMapperAutoConfiguration.Companion.PAYLOAD_OBJECT_MAPPER
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.context.annotation.ImportCandidates
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue

internal class FallbackPayloadObjectMapperAutoConfigurationTest {
  private val runner = ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(FallbackPayloadObjectMapperAutoConfiguration::class.java))

  @Test
  fun `registers fallback through Spring Boot auto configuration metadata`() {
    assertThat(ImportCandidates.load(org.springframework.boot.autoconfigure.AutoConfiguration::class.java, javaClass.classLoader).candidates)
      .contains(FallbackPayloadObjectMapperAutoConfiguration::class.java.name)
    runner.run { context ->
      assertThat(context).hasSingleBean(ObjectMapper::class.java)
      val mapper = context.getBean(ObjectMapper::class.java)
      val state: DataEntryState = ProcessingType.IN_PROGRESS.of("review")
      assertThat(mapper.readValue<DataEntryState>(mapper.writeValueAsString(state))).isEqualTo(state)
    }
  }

  @Test
  fun `backs off for a qualified Jackson 3 mapper`() {
    runner.withUserConfiguration(CustomMapperConfiguration::class.java).run { context ->
      assertThat(context).hasSingleBean(ObjectMapper::class.java)
      assertThat(context).doesNotHaveBean("taskCollectorJsonMapper")
      assertThat(context.getBean(ObjectMapper::class.java)).isSameAs(context.getBean("customMapper"))
    }
  }

  @Test
  fun `unqualified mapper does not suppress fallback`() {
    runner.withBean("otherMapper", ObjectMapper::class.java, { jacksonObjectMapper() }).run { context ->
      assertThat(context).hasBean("taskCollectorJsonMapper")
      assertThat(context.getBeansOfType(ObjectMapper::class.java)).hasSize(2)
    }
  }

  @Test
  fun `Jackson 2 and Jackson 3 fallback mappers coexist`() {
    runner.withConfiguration(AutoConfigurations.of(Jackson2Fallback::class.java)).run { context ->
      assertThat(context).hasSingleBean(ObjectMapper::class.java)
      assertThat(context).hasSingleBean(com.fasterxml.jackson.databind.ObjectMapper::class.java)
    }
  }

  @Configuration(proxyBeanMethods = false)
  class CustomMapperConfiguration {
    @Bean
    @Qualifier(PAYLOAD_OBJECT_MAPPER)
    fun customMapper(): ObjectMapper = jacksonObjectMapper()
  }
}
