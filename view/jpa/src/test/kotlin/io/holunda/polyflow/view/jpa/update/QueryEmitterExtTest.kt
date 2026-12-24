package io.holunda.polyflow.view.jpa.update

import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.ProcessDefinition
import io.holunda.polyflow.view.Task
import io.holunda.polyflow.view.TaskWithDataEntries
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.polyflow.view.query.data.DataEntriesForDataEntryTypeQuery
import io.holunda.polyflow.view.query.data.DataEntriesQueryResult
import io.holunda.polyflow.view.query.data.DataEntryForIdentityQuery
import io.holunda.polyflow.view.query.process.ProcessDefinitionsStartableByUserQuery
import io.holunda.polyflow.view.query.task.TaskForIdQuery
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.queryhandling.SubscriptionQueryUpdateMessage
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

internal class QueryEmitterExtTest {

  @Test
  fun `data-entry updates retain revision metadata and match the query's payload type`() {
    val emitter = mock<QueryUpdateEmitter>()
    val entry = mock<DataEntry>()
    emitter.updateDataEntryQuery(entry, RevisionValue(42))
    val identity = argumentCaptor<Any>()
    verify(emitter).emit(eq(DataEntryForIdentityQuery::class.java), any(), identity.capture())
    val identityMessage = identity.firstValue as SubscriptionQueryUpdateMessage
    assertThat(identityMessage.payload()).isSameAs(entry)
    assertThat(RevisionValue.fromMetaData(identityMessage.metadata())).isEqualTo(RevisionValue(42))

    val type = argumentCaptor<Any>()
    verify(emitter).emit(eq(DataEntriesForDataEntryTypeQuery::class.java), any(), type.capture())
    val typeMessage = type.firstValue as SubscriptionQueryUpdateMessage
    assertThat(requireNotNull(typeMessage.payloadAs(DataEntriesQueryResult::class.java)).elements).containsExactly(entry)
    assertThat(RevisionValue.fromMetaData(typeMessage.metadata())).isEqualTo(RevisionValue(42))
  }

  @Test
  fun `process-definition updates declare a list payload`() {
    val emitter = mock<QueryUpdateEmitter>()
    val definition = mock<ProcessDefinition>()
    emitter.updateProcessDefinitionQuery(definition)
    val update = argumentCaptor<Any>()
    verify(emitter).emit(eq(ProcessDefinitionsStartableByUserQuery::class.java), any(), update.capture())
    val message = update.firstValue as SubscriptionQueryUpdateMessage
    assertThat(message.payload()).isEqualTo(listOf(definition))
    assertThat(message.payloadType()).isEqualTo(List::class.java)
  }

  @Test
  fun `task-id updates declare a task payload`() {
    val emitter = mock<QueryUpdateEmitter>()
    val task = mock<Task>()
    val entry = mock<TaskWithDataEntries>()
    whenever(entry.task).thenReturn(task)
    emitter.updateTaskQuery(entry)
    val update = argumentCaptor<Any>()
    verify(emitter).emit(eq(TaskForIdQuery::class.java), any(), update.capture())
    val message = update.firstValue as SubscriptionQueryUpdateMessage
    assertThat(message.payload()).isSameAs(task)
    assertThat(message.payloadType()).isEqualTo(Task::class.java)
  }
}
