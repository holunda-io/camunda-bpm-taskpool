package io.holunda.polyflow.taskpool.core.task

import io.holunda.camunda.taskpool.api.task.CreateTaskCommand
import io.holunda.camunda.taskpool.api.task.EngineTaskCommand
import io.holunda.camunda.taskpool.api.task.EngineTaskCommandFilter
import io.holunda.polyflow.taskpool.core.loadOptional
import org.axonframework.modelling.StateManager
import org.axonframework.messaging.core.unitofwork.UnitOfWorkFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

/**
 * Filter checking the tasks in the event store.
 */
@Component
@ConditionalOnProperty(
  prefix = "polyflow.integration.collector.camunda.task.importer",
  name = ["task-filter-type"],
  havingValue = "eventstore",
  matchIfMissing = false
)
class TaskAggregateEngineTaskCommandFilter(
  private val stateManager: StateManager,
  private val unitOfWorkFactory: UnitOfWorkFactory
) : EngineTaskCommandFilter {

  override fun test(engineTaskCommand: EngineTaskCommand): Boolean {
    if (engineTaskCommand !is CreateTaskCommand) return false
    return unitOfWorkFactory.create().executeWithResult { context ->
      requireNotNull(stateManager.repository(TaskAggregate::class.java, String::class.java))
        .loadOptional(engineTaskCommand.id, context).thenApply { it.isEmpty }
    }.join()
  }
}
