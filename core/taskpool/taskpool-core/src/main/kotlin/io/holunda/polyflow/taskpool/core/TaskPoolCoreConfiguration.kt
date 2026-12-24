package io.holunda.polyflow.taskpool.core

import com.fasterxml.jackson.databind.ObjectMapper
import io.holunda.polyflow.bus.jackson.JsonAutoDetectAnyVisibility
import io.holunda.polyflow.taskpool.core.task.TaskAggregate
import org.axonframework.common.caching.Cache
import org.axonframework.common.caching.WeakReferenceCache
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.Configuration
import org.axonframework.modelling.repository.Repository
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import java.util.Optional
import java.util.concurrent.CompletableFuture

/**
 * Main configuration of the task pool core.
 */
@Configuration
@ComponentScan
class TaskPoolCoreConfiguration {

  /**
   * Constants for bean names.
   */
  companion object {
    const val TASK_AGGREGATE_REPOSITORY = "taskAggregateRepository"
    const val TASK_CACHE = "taskCache"
    const val PROCESS_DEFINITION_AGGREGATE_REPOSITORY = "processDefinitionAggregateRepository"
    const val PROCESS_INSTANCE_AGGREGATE_REPOSITORY = "processInstanceAggregateRepository"
  }

  /**
   * Configures Jackson's object mapper.
   * @param object mapper to configure.
   */
  fun configureJackson(objectMapper: ObjectMapper) {
    objectMapper.configurePolyflowJacksonObjectMapperForTaskPool()
  }

  /**
   * Use weak reference cache.
   */
  @Bean(TASK_CACHE)
  fun taskCache(): Cache = WeakReferenceCache()
}

/**
 * Loads entity state within the processing context, returning empty when no events exist.
 * Repository and storage failures propagate to the returned future.
 */
fun <T : Any> Repository<String, T>.loadOptional(id: String, context: ProcessingContext): CompletableFuture<Optional<T>> =
  load(id, context).thenApply { Optional.ofNullable(it.entity()) }

/**
 * Extending optional to be able to react on presence and absence with kotlin callback functions.
 * @param presentConsumer consumer if present.
 * @param missingCallback callback if absent.
 */
fun <T> Optional<T>.ifPresentOrElse(presentConsumer: (T) -> Unit, missingCallback: () -> Unit) {
  if (this.isPresent) {
    presentConsumer(this.get())
  } else {
    missingCallback()
  }
}

/**
 * Extension function to configure Jackson Object Mapper.
 */
fun ObjectMapper.configurePolyflowJacksonObjectMapperForTaskPool(): ObjectMapper {
  addMixIn(TaskAggregate::class.java, JsonAutoDetectAnyVisibility::class.java)
  return this
}

