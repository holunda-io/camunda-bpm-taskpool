package io.holunda.polyflow.view.simple.service

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionSuspendedEvent
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionActivatedEvent
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionUnregisteredEvent
import io.holunda.polyflow.view.ProcessDefinition
import io.holunda.polyflow.view.ProcessDefinitionState
import io.holunda.polyflow.view.query.process.ProcessDefinitionApi
import io.holunda.polyflow.view.query.process.ProcessDefinitionsStartableByUserQuery
import org.axonframework.messaging.core.annotation.Namespace
import org.axonframework.messaging.eventhandling.annotation.EventHandler
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.queryhandling.annotation.QueryHandler
import org.springframework.stereotype.Component
import java.util.*
import java.util.concurrent.ConcurrentHashMap

private val logger = KotlinLogging.logger {}

/**
 * Simple projection for process definitions.
 */
@Component
@Namespace(SimpleServiceViewProcessingGroup.PROCESSING_GROUP)
class SimpleProcessDefinitionService(
  private val queryUpdateEmitter: QueryUpdateEmitter,
  private val processDefinitions: MutableMap<String, TreeSet<ProcessDefinition>> = ConcurrentHashMap()
) : ProcessDefinitionApi {

  /**
   * React on process definition registration.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: ProcessDefinitionRegisteredEvent) {

    logger.debug { "New process definition with id ${event.processDefinitionId} registered (${event.processName}, ${event.applicationName})." }

    val entry = ProcessDefinition(
      processDefinitionId = event.processDefinitionId,
      processDefinitionKey = event.processDefinitionKey,
      processDefinitionVersion = event.processDefinitionVersion,
      processDescription = event.processDescription,
      processName = event.processName,
      processVersionTag = event.processVersionTag,
      applicationName = event.applicationName,
      candidateStarterGroups = event.candidateStarterGroups,
      candidateStarterUsers = event.candidateStarterUsers,
      formKey = event.formKey,
      startableFromTasklist = event.startableFromTasklist,
      payload = event.payload,
    )

    processDefinitions
      .getOrPut(event.processDefinitionKey) { TreeSet { val1, val2 -> val1.processDefinitionVersion.compareTo(val2.processDefinitionVersion) } }
      .add(entry)

    queryUpdateEmitter.emit(ProcessDefinitionsStartableByUserQuery::class.java, { query -> query.applyFilter(entry) }, entry)
  }

  /**
   * Marks the affected definition as suspended.
   */
  @EventHandler
  fun on(event: ProcessDefinitionSuspendedEvent) = updateState(event.processDefinitionId, ProcessDefinitionState.SUSPENDED)

  /**
   * Marks the affected definition as active.
   */
  @EventHandler
  fun on(event: ProcessDefinitionActivatedEvent) = updateState(event.processDefinitionId, ProcessDefinitionState.ACTIVE)

  /**
   * Removes an unregistered definition from the projection.
   */
  @EventHandler
  fun on(event: ProcessDefinitionUnregisteredEvent) {
    processDefinitions.values.forEach { definitions -> definitions.removeIf { it.processDefinitionId == event.processDefinitionId } }
  }

  private fun updateState(processDefinitionId: String, state: ProcessDefinitionState) {
    processDefinitions.values.forEach { definitions ->
      definitions.firstOrNull { it.processDefinitionId == processDefinitionId }?.let { definition ->
        definitions.remove(definition)
        definitions.add(definition.copy(state = state))
      }
    }
  }

  @QueryHandler
  override fun query(query: ProcessDefinitionsStartableByUserQuery): List<ProcessDefinition> =
    processDefinitions
      .values
      .map { it.last() }
      .filter { query.applyFilter(it) }

  /**
   * Read-only stored data.
   */
  fun getProcessDefinitions(): Map<String, Set<ProcessDefinition>> = processDefinitions.toMap()
}
