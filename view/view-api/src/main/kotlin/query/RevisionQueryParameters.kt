package io.holunda.polyflow.view.query

import org.axonframework.messaging.core.Metadata

/**
 * Minimum projection revision and optional query timeout.
 * @param minimalRevision lowest acceptable projection revision.
 * @param timeout timeout in seconds, or null to use the client's default.
 */
data class RevisionQueryParameters(val minimalRevision: Long, val timeout: Long? = null) {

  /**
   * Query metadata protocol.
   */
  companion object {
    /**
     * Minimum revision requested by the caller.
     */
    const val REVISION_KEY = RevisionValue.REVISION_KEY

    /**
     * Optional timeout in seconds.
     */
    const val QUERY_TIMEOUT_KEY = "queryTimeout"

    /**
     * Indicates that no minimum revision was requested.
     */
    val NOT_PRESENT = RevisionQueryParameters(Long.MIN_VALUE)

    /**
     * Decodes the minimum revision and optional timeout from Framework 5 metadata.
     */
    @JvmStatic
    fun fromMetaData(metaData: Metadata): RevisionQueryParameters {
      val revision = metaData[REVISION_KEY]?.toLongOrNull() ?: return NOT_PRESENT
      return RevisionQueryParameters(revision, metaData[QUERY_TIMEOUT_KEY]?.toLongOrNull())
    }
  }

  /**
   * Selects the explicit timeout or the supplied default, in seconds.
   */
  fun getTimeoutOrDefault(defaultTimeout: Long): Long = timeout ?: defaultTimeout

  /**
   * Encodes the request using the existing metadata keys and string values.
   */
  fun toMetaData(): Metadata = if (timeout == null) {
    Metadata.with(REVISION_KEY, minimalRevision.toString())
  } else {
    Metadata.with(REVISION_KEY, minimalRevision.toString()).and(QUERY_TIMEOUT_KEY, timeout.toString())
  }
}
