package io.holunda.polyflow.liquibase

import io.holunda.polyflow.liquibase.migration.JdbcTokenTable
import io.holunda.polyflow.liquibase.migration.TokenStoreUpgrade
import liquibase.Contexts
import liquibase.LabelExpression
import liquibase.Liquibase
import liquibase.database.DatabaseFactory
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.conversion.GeneralConverter
import org.axonframework.messaging.core.configuration.MessagingConfigurer
import org.axonframework.messaging.eventhandling.processing.streaming.token.GapAwareTrackingToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.GlobalSequenceTrackingToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.TokenEntry
import org.h2.tools.RunScript
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy
import org.hibernate.cfg.Configuration
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.sql.DriverManager
import java.util.Properties
import java.util.UUID

internal abstract class AbstractTokenUpgradeITest(private val fixture: AbstractLiquibaseTestFixture) {
  @Test
  fun `upgrades legacy JSON payloads on the native database and reads them with Framework 5`() = fixture.withApplication(CORE_DATABASE, "core") { jdbc ->
    val sourceRows = DriverManager.getConnection("jdbc:h2:mem:${UUID.randomUUID()}", "sa", "").use { source ->
      javaClass.getResourceAsStream("/fixtures/axon4/token-entry.sql")!!.reader().use { RunScript.execute(source, it) }
      source.createStatement().use { statement ->
        statement.executeQuery("select PROCESSOR_NAME, SEGMENT, TIMESTAMP, TOKEN_TYPE, TOKEN from TOKEN_ENTRY " +
          "where PROCESSOR_NAME in ('json-global','json-gap','json-uneven','json-empty')").use { rows ->
          buildList { while (rows.next()) add(FixtureRow(rows.getString(1), rows.getInt(2), rows.getString(3), rows.getString(4), rows.getBytes(5))) }
        }
      }
    }
    val dataSource = requireNotNull(jdbc.dataSource)
    dataSource.connection.use { connection ->
      val table = requireNotNull(JdbcTokenTable.find(connection, connection.schema))
      connection.createStatement().use { it.execute("alter table ${table.qualifiedName} drop column ${table.column("MASK")}") }
      connection.autoCommit = false
      for (row in sourceRows) {
        val columns = listOf("PROCESSOR_NAME", "SEGMENT", "TIMESTAMP", "TOKEN_TYPE", "TOKEN").joinToString(",", transform = table::column)
        connection.prepareStatement("insert into ${table.qualifiedName} ($columns) values (?, ?, ?, ?, ?)").use { statement ->
          statement.setString(1, row.processor)
          statement.setInt(2, row.segment)
          statement.setString(3, row.timestamp)
          statement.setString(4, row.type)
          if (connection.metaData.databaseProductName == "PostgreSQL" && row.payload != null) {
            statement.setBlob(5, ByteArrayInputStream(row.payload), row.payload.size.toLong())
          } else if (row.payload == null) {
            statement.setNull(5, if (connection.metaData.databaseProductName == "PostgreSQL") java.sql.Types.BIGINT else java.sql.Types.BLOB)
          } else {
            statement.setBinaryStream(5, ByteArrayInputStream(row.payload), row.payload.size.toLong())
          }
          statement.executeUpdate()
        }
      }
      connection.commit()
      val plan = TokenStoreUpgrade.plan(connection)
      assertThat(plan.problems).isEmpty()
      val database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(JdbcConnection(connection))
      val upgrade = Liquibase("db/changelog/polyflow/polyflow-axon5-token-upgrade.xml", ClassLoaderResourceAccessor(), database)
      upgrade.setChangeLogParameter("polyflow.axon5.tokens.processors-stopped", "true")
      upgrade.update(Contexts(), LabelExpression())
      assertThat(TokenStoreUpgrade.plan(connection).problems).isEmpty()
      assertThat(JdbcTokenTable.find(connection, connection.schema)!!.maskNullable).isFalse()
      connection.commit()
    }
    val configuration = MessagingConfigurer.create().build()
    try {
      val converter = configuration.getComponent(GeneralConverter::class.java)
      Configuration().addAnnotatedClass(TokenEntry::class.java)
        .setPhysicalNamingStrategy(CamelCaseToUnderscoresNamingStrategy())
        .addProperties(Properties().apply { put("hibernate.connection.datasource", dataSource) })
        // Exercise native reads against the retained baseline types; do not generate or alter schema.
        .setProperty("hibernate.hbm2ddl.auto", "none")
        .buildSessionFactory().use { factory ->
          factory.openSession().use { session ->
            val transaction = session.beginTransaction()
            assertThat(session.find(TokenEntry::class.java, TokenEntry.PK("json-global", 0)).getToken(converter))
              .isEqualTo(GlobalSequenceTrackingToken(37))
            assertThat(session.find(TokenEntry::class.java, TokenEntry.PK("json-gap", 0)).getToken(converter))
              .isEqualTo(GapAwareTrackingToken.newInstance(50, listOf(3L, 7L)))
            assertThat((0..2).map { session.find(TokenEntry::class.java, TokenEntry.PK("json-uneven", it)).segment.mask })
              .containsExactly(3, 1, 3)
            transaction.commit()
          }
        }
      dataSource.connection.use { connection ->
        connection.autoCommit = false
        val table = requireNotNull(JdbcTokenTable.find(connection, connection.schema))
        connection.createStatement().use { statement ->
          statement.executeQuery("select ${table.columns.keys.joinToString(",", transform = table::column)} from ${table.qualifiedName}").use { rows ->
            var count = 0
            while (rows.next()) {
              val original = sourceRows.single { it.processor == rows.getString(table.columns.getValue("PROCESSOR_NAME")) && it.segment == rows.getInt(table.columns.getValue("SEGMENT")) }
              val payload = if (connection.metaData.databaseProductName == "PostgreSQL") rows.getBlob(table.columns.getValue("TOKEN"))?.let { blob ->
                try { blob.binaryStream.use { it.readBytes() } } finally { blob.free() }
              } else rows.getBytes(table.columns.getValue("TOKEN"))
              assertThat(payload).isEqualTo(original.payload)
              assertThat(rows.getString(table.columns.getValue("TIMESTAMP"))).isEqualTo(original.timestamp)
              assertThat(rows.getString(table.columns.getValue("OWNER"))).isNull()
              count++
            }
            assertThat(count).isEqualTo(sourceRows.size)
          }
          statement.executeUpdate("delete from ${table.qualifiedName}")
        }
        connection.commit()
      }
    } finally { configuration.shutdown() }
  }

  private data class FixtureRow(val processor: String, val segment: Int, val timestamp: String, val type: String?, val payload: ByteArray?)
}
