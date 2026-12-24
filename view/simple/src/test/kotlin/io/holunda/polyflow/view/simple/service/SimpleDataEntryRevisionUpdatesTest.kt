package io.holunda.polyflow.view.simple.service

import io.holunda.camunda.taskpool.api.business.DataEntryCreatedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryUpdatedEvent
import io.holunda.polyflow.view.DataEntry
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.polyflow.view.query.data.DataEntriesForDataEntryTypeQuery
import io.holunda.polyflow.view.query.data.DataEntriesQueryResult
import io.holunda.polyflow.view.query.data.DataEntryForIdentityQuery
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.queryhandling.SubscriptionQueryUpdateMessage
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.util.function.Predicate

internal class SimpleDataEntryRevisionUpdatesTest {

  @Test
  fun `identity and entry-type subscribers receive correctly typed updates with revisions`() {
    val emitter = mock<QueryUpdateEmitter>()
    val service = SimpleDataEntryService(emitter)
    service.on(DataEntryCreatedEvent("invoice", "4711", "Invoice", "app", "initial"), RevisionValue(1).toMetaData())
    clearInvocations(emitter)
    service.on(DataEntryUpdatedEvent("invoice", "4711", "Invoice", "app", "updated"), RevisionValue(2).toMetaData())

    val identityUpdate = argumentCaptor<Any>()
    val identityFilter = argumentCaptor<Predicate<in DataEntryForIdentityQuery>>()
    verify(emitter).emit(eq(DataEntryForIdentityQuery::class.java), identityFilter.capture(), identityUpdate.capture())
    val identityMessage = identityUpdate.firstValue as SubscriptionQueryUpdateMessage
    assertThat(requireNotNull(identityMessage.payloadAs(DataEntry::class.java)).name).isEqualTo("updated")
    assertThat(RevisionValue.fromMetaData(identityMessage.metadata())).isEqualTo(RevisionValue(2))
    assertThat(identityFilter.firstValue.test(DataEntryForIdentityQuery("invoice", "4711"))).isTrue
    assertThat(identityFilter.firstValue.test(DataEntryForIdentityQuery("invoice", "other"))).isFalse

    val typeUpdate = argumentCaptor<Any>()
    verify(emitter).emit(eq(DataEntriesForDataEntryTypeQuery::class.java), any(), typeUpdate.capture())
    val typeMessage = typeUpdate.firstValue as SubscriptionQueryUpdateMessage
    assertThat(requireNotNull(typeMessage.payloadAs(DataEntriesQueryResult::class.java)).elements).hasSize(1)
    assertThat(RevisionValue.fromMetaData(typeMessage.metadata())).isEqualTo(RevisionValue(2))
  }
}
