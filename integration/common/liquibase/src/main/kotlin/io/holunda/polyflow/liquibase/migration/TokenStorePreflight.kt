package io.holunda.polyflow.liquibase.migration

import java.sql.Blob
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException

/**
 * Payload appearance only; none of these hints establishes deserialization compatibility.
 */
enum class TokenPayloadHint {
  /**
   * No token payload has been stored.
   */
  EMPTY,
  /**
   * The inspected prefix resembles JSON.
   */
  JSON_LIKE,
  /**
   * The inspected prefix resembles XML.
   */
  XML_LIKE,
  /**
   * The payload is unfamiliar or cannot be read with the supplied connection.
   */
  UNKNOWN
}

/**
 * Inspected token identity and format, without exposing the stored payload or owner.
 */
data class TokenEntryInspection(
  val processorName: String,
  val segment: Int,
  val mask: Int?,
  val tokenType: String?,
  val hasOwnerValue: Boolean,
  val payloadHint: TokenPayloadHint
)

/**
 * Schema and token inventory; this is not an upgrade-readiness verdict.
 */
data class TokenStoreInspection(
  val tablePresent: Boolean,
  val maskColumnPresent: Boolean,
  val entries: List<TokenEntryInspection>
)

/**
 * Inspects the native JPA token table without changing connection settings, schema or rows.
 * Call on a quiesced copy with read-only credentials. The caller owns the connection
 * and transaction; some drivers require a transaction to read large objects.
 */
object TokenStorePreflight {
  private const val PREFIX_BYTES = 512

  /**
   * Inspects TOKEN_ENTRY in the selected schema using JDBC metadata for physical identifiers.
   * Payload hints inspect at most 512 bytes and never deserialize legacy classes or XML.
   * @param connection caller-owned connection, which remains open and unmodified.
   * @param schema schema to inspect; defaults to the connection's current schema.
   */
  fun inspect(connection: Connection, schema: String? = connection.schema): TokenStoreInspection {
    val metadata = connection.metaData
    val table = metadata.getTables(connection.catalog, schema, "%", arrayOf("TABLE")).use { tables ->
      val matches = mutableListOf<Pair<String?, String>>()
      while (tables.next()) {
        val name = tables.getString("TABLE_NAME")
        if (name.equals("TOKEN_ENTRY", ignoreCase = true)) matches += tables.getString("TABLE_SCHEM") to name
      }
      require(matches.size <= 1) { "Multiple TOKEN_ENTRY tables found; select an explicit schema." }
      matches.singleOrNull()
    } ?: return TokenStoreInspection(false, false, emptyList())
    val columns = metadata.getColumns(connection.catalog, table.first, table.second, "%").use { result ->
      buildMap {
        while (result.next()) {
          val name = result.getString("COLUMN_NAME")
          put(name.uppercase(), name)
        }
      }
    }
    val required = listOf("PROCESSOR_NAME", "SEGMENT", "TOKEN_TYPE", "OWNER", "TOKEN")
    require(columns.keys.containsAll(required)) { "TOKEN_ENTRY is missing required native token columns." }
    val quote = metadata.identifierQuoteString.trim()
    fun quoted(identifier: String): String = if (quote.isEmpty()) identifier else quote + identifier.replace(quote, quote + quote) + quote
    val qualifiedTable = listOfNotNull(table.first, table.second).joinToString(".", transform = ::quoted)
    val hasMask = "MASK" in columns
    val selected = (required + if (hasMask) listOf("MASK") else emptyList()).joinToString(", ") { quoted(columns.getValue(it)) }
    val entries = connection.createStatement().use { statement ->
      statement.executeQuery("select $selected from $qualifiedTable").use { rows ->
        buildList {
          while (rows.next()) {
            add(TokenEntryInspection(
              rows.getString(columns.getValue("PROCESSOR_NAME")),
              rows.getInt(columns.getValue("SEGMENT")),
              if (hasMask) rows.getInt(columns.getValue("MASK")).let { if (rows.wasNull()) null else it } else null,
              rows.getString(columns.getValue("TOKEN_TYPE")),
              rows.getString(columns.getValue("OWNER")) != null,
              payloadHint(rows, columns.getValue("TOKEN"))
            ))
          }
        }
      }
    }
    return TokenStoreInspection(true, hasMask, entries.sortedWith(compareBy({ it.processorName }, { it.segment })))
  }

  private fun payloadHint(rows: ResultSet, column: String): TokenPayloadHint {
    return try {
    val value = rows.getObject(column)
    val bytes = when (value) {
      null -> null
      is ByteArray -> value.take(PREFIX_BYTES).toByteArray()
      is Blob -> readBlob(value)
      // PostgreSQL represents an oid-backed large object as a number.
      is Number -> readBlob(rows.getBlob(column))
      else -> return TokenPayloadHint.UNKNOWN
    }
    if (bytes == null) TokenPayloadHint.EMPTY else {
      when (bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trimStart().firstOrNull()) {
        '{', '[' -> TokenPayloadHint.JSON_LIKE
        '<' -> TokenPayloadHint.XML_LIKE
        else -> TokenPayloadHint.UNKNOWN
      }
    }
    } catch (_: SQLException) {
      TokenPayloadHint.UNKNOWN
    }
  }

  private fun readBlob(blob: Blob): ByteArray = try {
    blob.binaryStream.use { it.readNBytes(PREFIX_BYTES) }
  } finally {
    blob.free()
  }
}
