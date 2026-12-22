package io.holunda.polyflow.liquibase.migration

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.h2.tools.RunScript
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.util.UUID

internal class Axon4TokenFixturePreflightTest {
  @Test
  fun `preflight inventories real Axon 4 token rows without loading Axon 4 classes`() {
    assertThatThrownBy { Class.forName("org.axonframework.eventhandling.tokenstore.jpa.JpaTokenStore") }
      .isInstanceOf(ClassNotFoundException::class.java)
    val database = System.getProperty("polyflow.legacy-token-db")
    val inspection = if (database == null) inspectBundledExport() else inspectGeneratedDatabase(database)
    assertThat(inspection.tablePresent).isTrue()
    assertThat(inspection.maskColumnPresent).isFalse()
    assertThat(inspection.entries).hasSize(36)
    assertThat(inspection.entries.map { it.mask }).containsOnlyNulls()
    for ((format, expectedHint) in mapOf("json" to TokenPayloadHint.JSON_LIKE,
      "xml" to TokenPayloadHint.XML_LIKE, "java" to TokenPayloadHint.UNKNOWN)) {
      assertThat(inspection.entries.filter { it.processorName.startsWith("$format-") && it.processorName != "$format-empty" }
        .map { it.payloadHint }).hasSize(11).containsOnly(expectedHint)
      val global = inspection.entries.single { it.processorName == "$format-global" }
      assertThat(global.tokenType).isEqualTo("org.axonframework.eventhandling.GlobalSequenceTrackingToken")
      assertThat(global.payloadHint).isEqualTo(expectedHint)
      assertThat(global.hasOwnerValue).isFalse()
      val empty = inspection.entries.single { it.processorName == "$format-empty" }
      assertThat(empty.payloadHint).isEqualTo(TokenPayloadHint.EMPTY)
      assertThat(empty.tokenType).isNull()
      assertThat(inspection.entries.single { it.processorName == "$format-owned" }.hasOwnerValue).isTrue()
      assertThat(inspection.entries.filter { it.processorName == "$format-uneven" }.map { it.segment }).containsExactly(0, 1, 2)
      assertThat(inspection.entries.filter { it.processorName == "$format-gap" }.map { it.segment }).containsExactly(0, 1, 2, 3)
      assertThat(inspection.entries.single { it.processorName == "$format-replay" }.tokenType)
        .isEqualTo("org.axonframework.eventhandling.ReplayToken")
      assertThat(inspection.entries.single { it.processorName == "$format-multi" }.tokenType)
        .isEqualTo("org.axonframework.eventhandling.MultiSourceTrackingToken")
    }
    val report = Path.of(System.getProperty("basedir", System.getProperty("user.dir")), "target", "axon4-token-preflight.txt")
    Files.createDirectories(report.parent)
    Files.writeString(report, buildString {
      appendLine("Synthetic Axon Framework 4.13.2 token preflight")
      appendLine("source=${database ?: "bundled SQL export, loaded into an isolated database"}")
      appendLine("tablePresent=${inspection.tablePresent}; maskColumnPresent=${inspection.maskColumnPresent}; rows=${inspection.entries.size}")
      appendLine("processor | segment | mask | owner value | format hint | declared token type")
      inspection.entries.forEach { appendLine("${it.processorName} | ${it.segment} | ${it.mask} | ${it.hasOwnerValue} | ${it.payloadHint} | ${it.tokenType}") }
      appendLine("Format hints are not a compatibility verdict. No token payloads are included.")
    })
    println("Token preflight report: $report")
  }

  private fun inspectBundledExport(): TokenStoreInspection {
    val url = "jdbc:h2:mem:${UUID.randomUUID()}"
    return DriverManager.getConnection(url, "sa", "").use { setup ->
      requireNotNull(javaClass.getResourceAsStream("/fixtures/axon4/token-entry.sql")).reader().use {
        RunScript.execute(setup, it)
      }
      setup.createStatement().use {
        it.execute("create user FIXTURE_READER password ''")
        it.execute("grant select on TOKEN_ENTRY to FIXTURE_READER")
      }
      DriverManager.getConnection(url, "FIXTURE_READER", "").use { TokenStorePreflight.inspect(it) }
    }
  }

  private fun inspectGeneratedDatabase(database: String): TokenStoreInspection {
    val path = Path.of(database).toAbsolutePath().normalize()
    require(';' !in path.toString()) { "Supply an H2 file path, not JDBC parameters." }
    require(Files.isRegularFile(Path.of("$path.mv.db"))) { "Generated database does not exist: $path.mv.db" }
    val url = "jdbc:h2:file:$path;IFEXISTS=TRUE;ACCESS_MODE_DATA=r"
    return DriverManager.getConnection(url, "sa", "").use { TokenStorePreflight.inspect(it) }
  }
}
