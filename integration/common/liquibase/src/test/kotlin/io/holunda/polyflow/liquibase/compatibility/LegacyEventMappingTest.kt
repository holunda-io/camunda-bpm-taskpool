package io.holunda.polyflow.liquibase.compatibility

import org.h2.jdbcx.JdbcDataSource
import org.h2.tools.RunScript
import org.junit.jupiter.api.Test
import java.util.UUID

internal class LegacyEventMappingTest {
  @Test
  fun `native engine reads and appends against mapped legacy H2 schema`() {
    val dataSource = JdbcDataSource().apply { setURL("jdbc:h2:mem:${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1") }
    dataSource.connection.use { connection ->
      javaClass.getResourceAsStream("/db/changelog/polyflow/baseline/liquibase.h2.axonframework-4-core.sql")!!
        .reader().use { RunScript.execute(connection, it) }
    }
    try { LegacyEventMappingAssertions.verify(dataSource, "h2") }
    finally { dataSource.connection.use { it.createStatement().use { statement -> statement.execute("drop all objects") } } }
  }
}
