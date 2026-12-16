package io.holunda.polyflow.view.query

import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.core.Metadata
import org.junit.jupiter.api.Test

internal class RevisionMetadataTest {

  @Test
  fun `revisions round trip as decimal strings with the existing key`() {
    listOf(Long.MIN_VALUE, 0L, 42L, Long.MAX_VALUE).forEach { value ->
      val metadata = RevisionValue(value).toMetaData()
      assertThat(metadata["projectionRevision"]).isEqualTo(value.toString())
      assertThat(RevisionValue.fromMetaData(metadata)).isEqualTo(RevisionValue(value))
    }
  }

  @Test
  fun `missing and malformed revision values are unversioned`() {
    listOf(Metadata.emptyInstance(), Metadata.with("projectionRevision", "invalid"), Metadata.with("projectionRevision", "9223372036854775808"))
      .forEach { metadata ->
        assertThat(RevisionValue.fromMetaData(metadata)).isEqualTo(RevisionValue.NO_REVISION)
        assertThat(RevisionQueryParameters.fromMetaData(metadata)).isEqualTo(RevisionQueryParameters.NOT_PRESENT)
      }
  }

  @Test
  fun `query parameters preserve timeout in seconds`() {
    val parameters = RevisionQueryParameters(12, 5)
    val metadata = parameters.toMetaData()
    assertThat(metadata).containsEntry("projectionRevision", "12").containsEntry("queryTimeout", "5")
    assertThat(RevisionQueryParameters.fromMetaData(metadata)).isEqualTo(parameters)
    assertThat(parameters.getTimeoutOrDefault(30)).isEqualTo(5)
  }

  @Test
  fun `query timeout remains optional and malformed timeout uses the default`() {
    val parameters = RevisionQueryParameters(12)
    assertThat(parameters.toMetaData()).doesNotContainKey("queryTimeout")
    assertThat(RevisionQueryParameters.fromMetaData(parameters.toMetaData())).isEqualTo(parameters)
    val decoded = RevisionQueryParameters.fromMetaData(Metadata.with("projectionRevision", "12").and("queryTimeout", "invalid"))
    assertThat(decoded.getTimeoutOrDefault(30)).isEqualTo(30)
  }
}
