package io.holunda.polyflow.liquibase.migration

import java.sql.Connection
import java.sql.DatabaseMetaData

internal data class JdbcTokenTable(
  val schema: String?,
  val name: String,
  val columns: Map<String, String>,
  val maskNullable: Boolean,
  private val quote: String
) {
  val qualifiedName: String get() = listOfNotNull(schema, name).joinToString(".", transform = ::quoted)
  fun column(key: String): String = quoted(columns.getValue(key))
  private fun quoted(value: String): String = if (quote.isEmpty()) value else quote + value.replace(quote, quote + quote) + quote

  companion object {
    fun find(connection: Connection, schema: String?): JdbcTokenTable? {
      val metadata = connection.metaData
      val table = metadata.getTables(connection.catalog, schema, "%", arrayOf("TABLE")).use { result ->
        buildList {
          while (result.next()) {
            val name = result.getString("TABLE_NAME")
            if (name.equals("TOKEN_ENTRY", true)) add(result.getString("TABLE_SCHEM") to name)
          }
        }.also { require(it.size <= 1) { "Multiple TOKEN_ENTRY tables found; select an explicit schema." } }.singleOrNull()
      } ?: return null
      var maskNullable = true
      val columns = metadata.getColumns(connection.catalog, table.first, table.second, "%").use { result ->
        buildMap {
          while (result.next()) {
            val name = result.getString("COLUMN_NAME")
            put(name.uppercase(), name)
            if (name.equals("MASK", true)) maskNullable = result.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls
          }
        }
      }
      require(columns.keys.containsAll(listOf("PROCESSOR_NAME", "SEGMENT", "TOKEN_TYPE", "OWNER", "TOKEN"))) {
        "TOKEN_ENTRY is missing required native token columns."
      }
      return JdbcTokenTable(table.first, table.second, columns, maskNullable, metadata.identifierQuoteString.trim())
    }
  }
}
