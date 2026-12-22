package io.holunda.polyflow.liquibase.migration

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import java.util.UUID

internal class TokenStorePreflightTest {
  @Test
  fun `inspects old schema and format hints without rewriting tokens or transaction settings`() {
    connection().use { connection ->
      connection.createStatement().use { it.execute("""
        create table TOKEN_ENTRY (
          PROCESSOR_NAME varchar(255), SEGMENT integer, TOKEN_TYPE varchar(255),
          OWNER varchar(255), TOKEN blob, primary key (PROCESSOR_NAME, SEGMENT)
        )
      """.trimIndent()) }
      val payloads = listOf("\uFEFF {}".toByteArray(), " <token/>".toByteArray(), byteArrayOf(0, 1, 2), null, byteArrayOf())
      payloads.forEachIndexed { index, bytes ->
        connection.prepareStatement("insert into TOKEN_ENTRY values (?, ?, ?, ?, ?)").use {
          it.setString(1, "processor")
          it.setInt(2, index)
          it.setString(3, "legacy.TrackingToken")
          it.setString(4, if (index == 0) "node" else null)
          it.setBytes(5, bytes)
          it.executeUpdate()
        }
      }
      connection.autoCommit = false
      val result = TokenStorePreflight.inspect(connection)
      assertThat(result.tablePresent).isTrue()
      assertThat(result.maskColumnPresent).isFalse()
      assertThat(result.entries.map { it.segment }).containsExactly(0, 1, 2, 3, 4)
      assertThat(result.entries.map { it.payloadHint }).containsExactly(
        TokenPayloadHint.JSON_LIKE, TokenPayloadHint.XML_LIKE, TokenPayloadHint.UNKNOWN, TokenPayloadHint.EMPTY, TokenPayloadHint.UNKNOWN)
      assertThat(result.entries.map { it.mask }).containsOnlyNulls()
      assertThat(result.entries.map { it.tokenType }).containsOnly("legacy.TrackingToken")
      assertThat(result.entries.map { it.hasOwnerValue }).containsExactly(true, false, false, false, false)
      assertThat(connection.autoCommit).isFalse()
      assertThat(connection.isClosed).isFalse()
      connection.createStatement().use { statement ->
        statement.executeQuery("select TOKEN from TOKEN_ENTRY order by SEGMENT").use { rows ->
          payloads.forEach { bytes ->
            assertThat(rows.next()).isTrue()
            assertThat(rows.getBytes(1)).isEqualTo(bytes)
          }
        }
      }
    }
  }

  @Test
  fun `reports absent and fresh tables and preserves null versus zero masks`() {
    connection().use { connection ->
      assertThat(TokenStorePreflight.inspect(connection)).isEqualTo(TokenStoreInspection(false, false, emptyList()))
      connection.createStatement().use {
        it.execute("create table TOKEN_ENTRY (PROCESSOR_NAME varchar, SEGMENT integer, TOKEN_TYPE varchar, OWNER varchar, TOKEN blob, MASK integer)")
        it.execute("insert into TOKEN_ENTRY values ('p', 0, null, null, null, 0), ('p', 1, null, null, null, null)")
      }
      val result = TokenStorePreflight.inspect(connection)
      assertThat(result.maskColumnPresent).isTrue()
      assertThat(result.entries.map { it.mask }).containsExactly(0, null)
    }
  }

  private fun connection() = DriverManager.getConnection("jdbc:h2:mem:${UUID.randomUUID()}")
}
