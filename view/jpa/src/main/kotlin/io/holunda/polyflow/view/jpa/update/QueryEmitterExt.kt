package io.holunda.polyflow.view.jpa.update

import io.holunda.polyflow.view.query.QueryResponseMessages
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.ProcessDefinition
import io.holunda.polyflow.view.ProcessInstance
import io.holunda.polyflow.view.TaskWithDataEntries
import io.holunda.polyflow.view.Task
import io.holunda.polyflow.view.query.data.DataEntriesForDataEntryTypeQuery
import io.holunda.polyflow.view.query.data.DataEntriesForUserQuery
import io.holunda.polyflow.view.query.data.DataEntriesQuery
import io.holunda.polyflow.view.query.data.DataEntriesQueryResult
import io.holunda.polyflow.view.query.data.DataEntryForIdentityQuery
import io.holunda.polyflow.view.query.process.ProcessDefinitionsStartableByUserQuery
import io.holunda.polyflow.view.query.process.ProcessInstanceQueryResult
import io.holunda.polyflow.view.query.process.ProcessInstancesByStateQuery
import io.holunda.polyflow.view.query.task.*
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter


/**
 * Updates queries for process definitions.
 * @param entry entry to notify about.
 */
fun QueryUpdateEmitter.updateProcessDefinitionQuery(entry: ProcessDefinition) {
  this.emit(
    ProcessDefinitionsStartableByUserQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage<List<ProcessDefinition>>(
      payload = listOf(entry)
    )
  )
}

/**
 * Updates subscription queries for data entries.
 * @param entry entry to notify about.
 * @param revisionValue revision.
 */
fun QueryUpdateEmitter.updateDataEntryQuery(entry: DataEntry, revisionValue: RevisionValue) {

  this.emit(
    DataEntriesForUserQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage(
      payload = DataEntriesQueryResult(elements = listOf(entry)),
      metaData = revisionValue.toMetaData()
    )
  )
  this.emit(
    DataEntryForIdentityQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage(
      payload = entry,
      metaData = revisionValue.toMetaData()
    )
  )
  this.emit(
    DataEntriesForDataEntryTypeQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage(
      payload = DataEntriesQueryResult(elements = listOf(entry)),
      metaData = revisionValue.toMetaData()
    )
  )
  this.emit(
    DataEntriesQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage(
      payload = DataEntriesQueryResult(elements = listOf(entry)),
      metaData = revisionValue.toMetaData()
    )
  )
}

/**
 * Updates subscription queries for process instances.
 * @param entry entry to notify about.
 */
fun QueryUpdateEmitter.updateProcessInstanceQuery(entry: ProcessInstance) {
  this.emit(
    ProcessInstancesByStateQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage<ProcessInstanceQueryResult>(
      payload = ProcessInstanceQueryResult(listOf(entry))
    )
  )
}

/**
 * Updates subscription queries for tasks.
 * @param entry task to send update about.
 */
fun QueryUpdateEmitter.updateTaskQuery(entry: TaskWithDataEntries) {

  this.emit(
    TaskForIdQuery::class.java,
    { query -> query.applyFilter(entry.task) },
    QueryResponseMessages.asSubscriptionUpdateMessage<Task>(
      payload = entry.task
    )
  )

  this.emit(
    TasksForApplicationQuery::class.java,
    { query -> query.applyFilter(entry.task) },
    QueryResponseMessages.asSubscriptionUpdateMessage<TaskQueryResult>(
      payload = TaskQueryResult(elements = listOf(entry.task))
    )
  )

  this.emit(
    TasksForUserQuery::class.java,
    { query -> query.applyFilter(entry.task) },
    QueryResponseMessages.asSubscriptionUpdateMessage<TaskQueryResult>(
      payload = TaskQueryResult(elements = listOf(entry.task))
    )
  )

  this.emit(
    TaskWithDataEntriesForIdQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage<TaskWithDataEntries>(
      payload = entry
    )
  )

  this.emit(
    TasksWithDataEntriesForUserQuery::class.java,
    { query -> query.applyFilter(entry) },
    QueryResponseMessages.asSubscriptionUpdateMessage<TasksWithDataEntriesQueryResult>(
      payload = TasksWithDataEntriesQueryResult(
        elements = listOf(entry)
      )
    )
  )
}
