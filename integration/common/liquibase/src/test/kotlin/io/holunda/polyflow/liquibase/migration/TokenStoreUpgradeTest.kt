package io.holunda.polyflow.liquibase.migration

import liquibase.Contexts
import liquibase.LabelExpression
import liquibase.Liquibase
import liquibase.database.DatabaseFactory
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.conversion.GeneralConverter
import org.axonframework.messaging.core.configuration.MessagingConfigurer
import org.axonframework.messaging.eventhandling.processing.streaming.token.GapAwareTrackingToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.GlobalSequenceTrackingToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.ConfigToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.TokenEntry
import org.h2.tools.RunScript
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy
import org.hibernate.cfg.Configuration
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID

internal class TokenStoreUpgradeTest {
  @Test
  fun `upgrades authentic supported JSON tokens without changing positions or bytes`() = fixture { connection ->
    supportedOnly(connection)
    connection.createStatement().use { it.executeUpdate("insert into TOKEN_ENTRY (PROCESSOR_NAME, SEGMENT, OWNER, TIMESTAMP, TOKEN, TOKEN_TYPE) values ('__config', 0, null, '2020-01-01T00:00:00Z', " +
      "stringtoutf8('{\"config\":{\"id\":\"synthetic-store-id\"}}'), 'org.axonframework.eventhandling.tokenstore.ConfigToken')") }
    val before = snapshot(connection)
    val plan = TokenStoreUpgrade.plan(connection)
    assertThat(plan.problems).isEmpty()
    assertThat(plan.assignments.filter { it.processorName == "json-uneven" }.map { it.mask }).containsExactly(3, 1, 3)
    upgrade(connection)
    assertThat(snapshot(connection)).isEqualTo(before)
    assertThat(TokenStoreUpgrade.plan(connection).problems).isEmpty()
    assertThat(TokenStoreUpgrade.plan(connection).assignments).allSatisfy {
      assertThat(it.previousMask).isEqualTo(it.mask)
      assertThat(it.previousType).isEqualTo(it.targetType)
    }
    assertThat(JdbcTokenTable.find(connection, connection.schema)!!.maskNullable).isFalse()
    assertNativeReadability(connection)
    upgrade(connection)
    assertThat(snapshot(connection)).isEqualTo(before)
  }

  @Test
  fun `mixed fixture blocks before token DDL and retains all rows`() = fixture { connection ->
    val before = snapshot(connection)
    val plan = TokenStoreUpgrade.plan(connection)
    assertThat(plan.problems).anyMatch { it.contains("OWNER_PRESENT") }
      .anyMatch { it.contains("UNSUPPORTED_TOKEN_TYPE") }.anyMatch { it.contains("UNSUPPORTED_OR_INVALID_JSON") }
    assertThatThrownBy { upgrade(connection) }.hasStackTraceContaining("Token upgrade blocked")
    assertThat(TokenStorePreflight.inspect(connection).maskColumnPresent).isFalse()
    assertThat(snapshot(connection)).isEqualTo(before)
  }

  @Test
  fun `requires offline acknowledgement before schema changes`() = fixture { connection ->
    supportedOnly(connection)
    assertThatThrownBy { upgrade(connection, false) }.hasStackTraceContaining("processors-stopped=true")
    assertThat(TokenStorePreflight.inspect(connection).maskColumnPresent).isFalse()
  }

  @Test
  fun `resumes nullable MASK but refuses inconsistent existing masks`() = fixture { connection ->
    supportedOnly(connection)
    connection.createStatement().use { it.execute("alter table TOKEN_ENTRY add MASK int") }
    upgrade(connection)
    assertThat(JdbcTokenTable.find(connection, connection.schema)!!.maskNullable).isFalse()
    connection.createStatement().use { it.executeUpdate("update TOKEN_ENTRY set MASK = 7 where PROCESSOR_NAME = 'json-global'") }
    assertThat(TokenStoreUpgrade.plan(connection).problems).anyMatch { it.contains("INCONSISTENT_MASK") }
  }

  @ParameterizedTest
  @ValueSource(strings = ["{\"globalIndex\":37,\"extra\":true}", "{\"globalIndex\":37,\"globalIndex\":38}",
    "{\"globalIndex\":37} {}", "{\"globalIndex\":-2}", "{\"globalIndex\":1.5}", "{\"globalIndex\":9223372036854775808}", "<token>37</token>"])
  fun `rejects invalid and ambiguous global payloads`(json: String) = fixture { connection ->
    connection.createStatement().use { it.executeUpdate("delete from TOKEN_ENTRY where PROCESSOR_NAME <> 'json-global'") }
    connection.prepareStatement("update TOKEN_ENTRY set TOKEN = ?").use { it.setBytes(1, json.toByteArray()); it.executeUpdate() }
    assertThat(TokenStoreUpgrade.plan(connection).problems).anyMatch { it.contains("UNSUPPORTED_OR_INVALID_JSON") }
  }

  @ParameterizedTest
  @ValueSource(strings = ["{\"index\":50,\"gaps\":[50]}", "{\"index\":50,\"gaps\":[3,3]}", "{\"index\":50,\"gaps\":[-1]}"])
  fun `rejects invalid gap sets`(json: String) = fixture { connection ->
    connection.createStatement().use { it.executeUpdate("delete from TOKEN_ENTRY where PROCESSOR_NAME <> 'json-gap'") }
    connection.prepareStatement("update TOKEN_ENTRY set TOKEN = ?").use { it.setBytes(1, json.toByteArray()); it.executeUpdate() }
    assertThat(TokenStoreUpgrade.plan(connection).problems).hasSize(4)
  }

  @Test
  fun `computes complete uneven layouts and rejects incomplete layouts`() {
    assertThat(TokenStoreUpgrade.segmentMasks(listOf(0))).containsExactlyEntriesOf(mapOf(0 to 0))
    assertThat(TokenStoreUpgrade.segmentMasks(listOf(0, 1, 3))).containsExactlyEntriesOf(mapOf(0 to 1, 1 to 3, 3 to 3))
    assertThat(TokenStoreUpgrade.segmentMasks(listOf(0, 1, 2, 3))).containsOnlyKeys(0, 1, 2, 3).containsValues(3)
    for (layout in listOf(listOf(1), listOf(0, 2), listOf(0, 1, 1), listOf(0, -1), listOf(0, 1, 4))) {
      assertThatThrownBy { TokenStoreUpgrade.segmentMasks(layout) }.isInstanceOf(IllegalArgumentException::class.java)
    }
  }

  @Test
  fun `default schema update blocks populated legacy stores and incomplete upgrades`() = fixture { connection ->
    supportedOnly(connection)
    val database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(JdbcConnection(connection))
    fun applyDefault() = Liquibase("db/changelog/polyflow/framework5-token-schema.xml", ClassLoaderResourceAccessor(), database)
      .update(Contexts(), LabelExpression())
    assertThatThrownBy { applyDefault() }.hasStackTraceContaining("run the offline token upgrade")
    assertThat(TokenStorePreflight.inspect(connection).maskColumnPresent).isFalse()
    connection.createStatement().use { it.execute("alter table TOKEN_ENTRY add MASK int") }
    assertThatThrownBy { applyDefault() }.hasStackTraceContaining("run the offline token upgrade")
  }

  @Test
  fun `default schema update adds MASK to an empty legacy store`() = fixture { connection ->
    connection.createStatement().use { it.executeUpdate("delete from TOKEN_ENTRY") }
    val database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(JdbcConnection(connection))
    Liquibase("db/changelog/polyflow/framework5-token-schema.xml", ClassLoaderResourceAccessor(), database)
      .update(Contexts(), LabelExpression())
    assertThat(JdbcTokenTable.find(connection, connection.schema)!!.maskNullable).isFalse()
  }

  @Test
  fun `rejects oversized payloads and inconsistent absent tokens`() = fixture { connection ->
    connection.createStatement().use { it.executeUpdate("delete from TOKEN_ENTRY where PROCESSOR_NAME <> 'json-global'") }
    connection.prepareStatement("update TOKEN_ENTRY set TOKEN = ?").use {
      it.setBytes(1, ByteArray(1_048_577) { 32 }); it.executeUpdate()
    }
    assertThat(TokenStoreUpgrade.plan(connection).problems).anyMatch { it.contains("PAYLOAD_TOO_LARGE") }
    connection.createStatement().use { it.executeUpdate("update TOKEN_ENTRY set TOKEN = null") }
    assertThat(TokenStoreUpgrade.plan(connection).problems).anyMatch { it.contains("INCONSISTENT_ABSENT_TOKEN") }
  }

  private fun fixture(action: (Connection) -> Unit) {
    DriverManager.getConnection("jdbc:h2:mem:${UUID.randomUUID()}", "sa", "").use { connection ->
      javaClass.getResourceAsStream("/fixtures/axon4/token-entry.sql")!!.reader().use { RunScript.execute(connection, it) }
      action(connection)
    }
  }

  private fun supportedOnly(connection: Connection) {
    connection.createStatement().use { it.executeUpdate("delete from TOKEN_ENTRY where PROCESSOR_NAME not in ('json-global','json-gap','json-uneven','json-empty')") }
  }

  private fun snapshot(connection: Connection): List<String> = connection.createStatement().use { statement ->
    statement.executeQuery("select PROCESSOR_NAME, SEGMENT, OWNER, TIMESTAMP, TOKEN from TOKEN_ENTRY order by PROCESSOR_NAME, SEGMENT").use { rows ->
      buildList { while (rows.next()) add(listOf(rows.getString(1), rows.getInt(2), rows.getString(3), rows.getString(4),
        rows.getBytes(5)?.joinToString()).joinToString("|")) }
    }
  }

  private fun upgrade(connection: Connection, stopped: Boolean = true) {
    val database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(JdbcConnection(connection))
    val liquibase = Liquibase("db/changelog/polyflow/polyflow-axon5-token-upgrade.xml", ClassLoaderResourceAccessor(), database)
    liquibase.setChangeLogParameter("polyflow.axon5.tokens.processors-stopped", stopped.toString())
    liquibase.update(Contexts(), LabelExpression())
  }

  private fun assertNativeReadability(connection: Connection) {
    val configuration = MessagingConfigurer.create().build()
    try {
      val converter = configuration.getComponent(GeneralConverter::class.java)
      Configuration().addAnnotatedClass(TokenEntry::class.java)
        .setPhysicalNamingStrategy(CamelCaseToUnderscoresNamingStrategy())
        .setProperty("hibernate.connection.url", connection.metaData.url)
        .setProperty("hibernate.connection.username", "sa")
        .setProperty("hibernate.hbm2ddl.auto", "validate")
        .buildSessionFactory().use { factory ->
          factory.openSession().use { session ->
            val global = session.find(TokenEntry::class.java, TokenEntry.PK("json-global", 0))
            assertThat(global.getToken(converter)).isEqualTo(GlobalSequenceTrackingToken(37))
            assertThat(global.segment.mask).isZero()
            val gap = session.find(TokenEntry::class.java, TokenEntry.PK("json-gap", 0)).getToken(converter)
            assertThat(gap).isEqualTo(GapAwareTrackingToken.newInstance(50, listOf(3L, 7L)))
            assertThat(session.find(TokenEntry::class.java, TokenEntry.PK("json-empty", 0)).getToken(converter)).isNull()
            assertThat(session.find(TokenEntry::class.java, TokenEntry.PK("__config", 0)).getToken(converter))
              .isEqualTo(ConfigToken(mapOf("id" to "synthetic-store-id")))
          }
        }
    } finally { configuration.shutdown() }
  }
}
