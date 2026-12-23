package io.holunda.polyflow.liquibase.migration

import com.fasterxml.jackson.core.JsonFactory
import com.fasterxml.jackson.core.StreamReadFeature
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.sql.Blob
import java.sql.Connection
import java.sql.ResultSet

/**
 * One planned mask/type update; payload and position bytes are never included or rewritten.
 */
data class TokenMaskAssignment(
  val processorName: String,
  val segment: Int,
  val mask: Int,
  val previousMask: Int?,
  val previousType: String?,
  val targetType: String?,
  val expectedTimestamp: String
)

/**
 * A read-only upgrade assessment. Every problem must be resolved before executing an upgrade.
 */
data class TokenUpgradePlan(
  val tableName: String,
  val maskColumnPresent: Boolean,
  val assignments: List<TokenMaskAssignment>,
  val problems: List<String>
)

/**
 * Plans a conservative JSON-only token upgrade for a stopped, quiescent store.
 * It does not change schema, connection settings, claims, payloads or rows.
 */
object TokenStoreUpgrade {
  private const val OLD = "org.axonframework.eventhandling."
  private const val CURRENT = "org.axonframework.messaging.eventhandling.processing.streaming.token."
  private const val MAX_PAYLOAD_BYTES = 1_048_576
  private val mapper = ObjectMapper(JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
    .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
  private val types = mapOf(
    "${OLD}GlobalSequenceTrackingToken" to "${CURRENT}GlobalSequenceTrackingToken",
    "${OLD}GapAwareTrackingToken" to "${CURRENT}GapAwareTrackingToken",
    "${OLD}tokenstore.ConfigToken" to "${CURRENT}store.ConfigToken"
  ).let { it + it.values.associateWith { value -> value } }

  /**
   * Reads complete segment sets and validates each supported token without deserializing classes.
   * JSON payloads larger than one MiB, unknown fields and unfamiliar token types are rejected.
   * @param connection caller-owned connection, including any transaction needed for LOB reads.
   * @param schema native token-table schema, defaulting to the current connection schema.
   */
  fun plan(connection: Connection, schema: String? = connection.schema): TokenUpgradePlan {
    val table = requireNotNull(JdbcTokenTable.find(connection, schema)) { "TOKEN_ENTRY does not exist." }
    require("TIMESTAMP" in table.columns) { "TOKEN_ENTRY has no TIMESTAMP column." }
    val hasMask = "MASK" in table.columns
    val problems = mutableListOf<String>()
    val rows = connection.createStatement().use { statement ->
      statement.executeQuery("select ${table.columns.keys.joinToString(",", transform = table::column)} from ${table.qualifiedName}").use { result ->
        buildList {
          while (result.next()) {
            val processor = result.getString(table.columns.getValue("PROCESSOR_NAME"))
            val segment = result.getInt(table.columns.getValue("SEGMENT"))
            val type = result.getString(table.columns.getValue("TOKEN_TYPE"))
            val label = "$processor[$segment]"
            if (result.getString(table.columns.getValue("OWNER")) != null) problems += "$label: OWNER_PRESENT; release claims using Axon 4 first."
            val payload = try { payload(result, table.columns.getValue("TOKEN")) } catch (_: Exception) {
              problems += "$label: UNREADABLE_PAYLOAD"
              byteArrayOf()
            }
            val target = validateToken(processor, segment, type, payload)
            if (target.second != null) problems += "$label: ${target.second}"
            val previousMask = if (hasMask) result.getInt(table.columns.getValue("MASK")).let { if (result.wasNull()) null else it } else null
            add(TokenMaskAssignment(processor, segment, 0, previousMask, type, target.first,
              result.getString(table.columns.getValue("TIMESTAMP"))))
          }
        }
      }
    }
    val assignments = rows.groupBy { it.processorName }.flatMap { (processor, entries) ->
      val masks = runCatching { segmentMasks(entries.map { it.segment }) }.getOrElse {
        problems += "$processor: INVALID_SEGMENT_LAYOUT"
        emptyMap()
      }
      entries.map { row ->
        val mask = masks[row.segment] ?: 0
        if (row.previousMask != null && row.previousMask != mask) problems += "$processor[${row.segment}]: INCONSISTENT_MASK"
        row.copy(mask = mask)
      }
    }.sortedWith(compareBy({ it.processorName }, { it.segment }))
    return TokenUpgradePlan(table.qualifiedName, hasMask, assignments, problems.sorted())
  }

  internal fun segmentMasks(ids: List<Int>): Map<Int, Int> {
    require(ids.size == ids.toSet().size && ids.all { it >= 0 } && (ids.isEmpty() || 0 in ids))
    if (ids.isEmpty()) return emptyMap()
    val wanted = ids.toSet()
    val leaves = mutableMapOf<Int, Int>()
    fun visit(id: Int, mask: Int) {
      val sibling = if (mask == Int.MAX_VALUE) -1 else id or (mask + 1)
      if (sibling in wanted) {
        val nextMask = (mask.toLong() * 2 + 1).toInt()
        visit(id, nextMask)
        visit(sibling, nextMask)
      } else leaves[id] = mask
    }
    visit(0, 0)
    require(leaves.keys == wanted)
    return leaves.toSortedMap()
  }

  private fun validateToken(processor: String, segment: Int, type: String?, bytes: ByteArray?): Pair<String?, String?> {
    if (bytes == null) return null to if (type == null && processor != "__config") null else "INCONSISTENT_ABSENT_TOKEN"
    val target = types[type] ?: return null to "UNSUPPORTED_TOKEN_TYPE: $type"
    if (bytes.size > MAX_PAYLOAD_BYTES) return target to "PAYLOAD_TOO_LARGE"
    val json = try { mapper.readTree(bytes) } catch (_: Exception) { null }
    val valid = when (target) {
      "${CURRENT}GlobalSequenceTrackingToken" -> processor != "__config" && fields(json, setOf("globalIndex")) && index(json!!["globalIndex"])
      "${CURRENT}GapAwareTrackingToken" -> processor != "__config" && validGaps(json)
      else -> processor == "__config" && segment == 0 && fields(json, setOf("config")) &&
        json!!["config"].isObject && json["config"].all { it.isTextual } && !json["config"]["id"]?.asText().isNullOrEmpty()
    }
    return target to if (valid) null else "UNSUPPORTED_OR_INVALID_JSON"
  }

  private fun validGaps(json: JsonNode?): Boolean {
    if (!fields(json, setOf("index", "gaps")) || !index(json!!["index"]) || !json["gaps"].isArray) return false
    val gaps = json["gaps"].toList()
    return gaps.all { it.isIntegralNumber && it.canConvertToLong() && it.longValue() >= 0 && it.longValue() < json["index"].longValue() } &&
      gaps.map { it.longValue() }.distinct().size == gaps.size
  }

  private fun fields(json: JsonNode?, keys: Set<String>): Boolean = json?.isObject == true && json.fieldNames().asSequence().toSet() == keys
  private fun index(value: JsonNode): Boolean = value.isIntegralNumber && value.canConvertToLong() && value.longValue() >= -1

  private fun payload(rows: ResultSet, column: String): ByteArray? = when (val value = rows.getObject(column)) {
    null -> null
    is ByteArray -> value
    is Blob -> readBlob(value)
    is Number -> readBlob(rows.getBlob(column))
    else -> byteArrayOf()
  }

  private fun readBlob(blob: Blob): ByteArray = try {
    blob.binaryStream.use { it.readNBytes(MAX_PAYLOAD_BYTES + 1) }
  } finally {
    blob.free()
  }
}
