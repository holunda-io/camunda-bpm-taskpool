package io.holunda.polyflow.bus.jackson3

import io.holunda.camunda.taskpool.api.business.AuthorizationChange
import io.holunda.camunda.taskpool.api.task.SourceReference
import io.holunda.polyflow.view.filter.Criterion
import io.holunda.polyflow.view.query.process.variable.ProcessVariableFilter
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.cfg.MapperBuilder

/**
 * Registers Polyflow type mappings and polymorphic mix-ins before building an immutable Jackson 3 mapper.
 * Kotlin support must be registered separately, for example through `jacksonMapperBuilder()`.
 */
fun <M : ObjectMapper, B : MapperBuilder<M, B>> B.configurePolyflowJacksonObjectMapper(): B = this
  .addModule(VariableMapTypeMappingModule())
  .addModule(DataEntryStateTypeMappingModule())
  .addMixIn(SourceReference::class.java, KotlinTypeInfo::class.java)
  .addMixIn(AuthorizationChange::class.java, KotlinTypeInfo::class.java)
  .addMixIn(Criterion::class.java, KotlinTypeInfo::class.java)
  .addMixIn(ProcessVariableFilter::class.java, KotlinTypeInfo::class.java)

/**
 * Helper to configure a Jackson 3 mapper builder from Java.
 */
class ObjectMapperConfigurationHelper {
  /**
   * Static configuration methods.
   */
  companion object {
    /**
     * Registers Polyflow modules and mix-ins on the supplied builder.
     * @param builder mapper builder to configure.
     * @return configured builder; call `build()` to create the mapper.
     */
    @JvmStatic
    fun <M : ObjectMapper, B : MapperBuilder<M, B>> configurePolyflowJacksonObjectMapper(builder: B): B =
      builder.configurePolyflowJacksonObjectMapper()
  }
}
