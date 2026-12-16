package io.holunda.polyflow.view.query

import org.axonframework.messaging.core.Metadata

/**
 * Projection revision carried in Framework 5 message metadata.
 * @param revision monotonically increasing projection revision.
 */
data class RevisionValue(val revision: Long) : Comparable<RevisionValue> {

  /**
   * Revision metadata protocol.
   */
  companion object {
    /**
     * Metadata key shared by events, query requests and query responses.
     */
    const val REVISION_KEY = "projectionRevision"

    /**
     * Indicates that a message carries no usable revision.
     */
    val NO_REVISION = RevisionValue(Long.MIN_VALUE)

    /**
     * Reads a decimal revision, treating absent or malformed values as unversioned.
     */
    @JvmStatic
    fun fromMetaData(metaData: Metadata): RevisionValue =
      metaData[REVISION_KEY]?.toLongOrNull()?.let(::RevisionValue) ?: NO_REVISION
  }

  /**
   * Encodes the revision as a string, as required by Framework 5 metadata.
   */
  fun toMetaData(): Metadata = Metadata.with(REVISION_KEY, revision.toString())

  /**
   * Compares projection revisions numerically.
   */
  override fun compareTo(other: RevisionValue): Int = revision.compareTo(other.revision)
}
