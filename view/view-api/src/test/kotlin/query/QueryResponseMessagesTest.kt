package io.holunda.polyflow.view.query

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

internal class QueryResponseMessagesTest {

  @Test
  fun `response and subscription update retain payload type and revision metadata`() {
    val metadata = RevisionValue(42).toMetaData()
    val response = QueryResponseMessages.asQueryResponseMessage("value", metadata)
    val update = QueryResponseMessages.asSubscriptionUpdateMessage("value", metadata)

    listOf(response, update).forEach { message ->
      assertThat(message.payload()).isEqualTo("value")
      assertThat(message.payloadType()).isEqualTo(String::class.java)
      assertThat(RevisionValue.fromMetaData(message.metadata())).isEqualTo(RevisionValue(42))
    }
  }

  @Test
  fun `absent response retains its declared type`() {
    val response = QueryResponseMessages.asQueryResponseMessage<String>(null)
    assertThat(response.payload()).isNull()
    assertThat(response.payloadType()).isEqualTo(String::class.java)
  }
}
