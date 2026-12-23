package io.holunda.polyflow.liquibase

import io.holunda.polyflow.liquibase.compatibility.AbstractLegacyEventMappingITest
import org.awaitility.Awaitility.await
import java.time.Duration
import org.junit.jupiter.api.Nested
import org.slf4j.LoggerFactory
import org.testcontainers.containers.output.Slf4jLogConsumer
import org.testcontainers.containers.OracleContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers

@Testcontainers
internal class OracleLiquibaseProvisioningITest : AbstractLiquibaseTestFixture() {
  override fun jdbcUrl(databaseName: String) = oracle.jdbcUrl

  @Nested
  inner class LegacyEvents : AbstractLegacyEventMappingITest(this@OracleLiquibaseProvisioningITest, "oracle")

  @Nested
  inner class TokenUpgrade : AbstractTokenUpgradeITest(this@OracleLiquibaseProvisioningITest)

  @Nested inner class Core : AbstractCoreLiquibaseProvisioningITest(this@OracleLiquibaseProvisioningITest, CORE_DATABASE)
  @Nested inner class View : AbstractViewLiquibaseProvisioningITest(this@OracleLiquibaseProvisioningITest, VIEW_DATABASE)

  companion object {

    @Container
    @JvmStatic
    val oracle = object : OracleContainer("gvenzl/oracle-xe:21-slim-faststart") {
      override fun waitUntilContainerStarted() {
        super.waitUntilContainerStarted()
        val registration = execInContainer("bash", "-c", """
          sqlplus -s / as sysdba <<'SQL'
          whenever sqlerror exit failure
          alter system set local_listener='(ADDRESS=(PROTOCOL=TCP)(HOST=127.0.0.1)(PORT=1521))' scope=memory;
          alter system register;
          SQL
        """.trimIndent())
        check(registration.exitCode == 0) { "Oracle listener registration failed: ${registration.stdout} ${registration.stderr}" }
        await().atMost(Duration.ofMinutes(2)).pollInterval(Duration.ofSeconds(1)).ignoreExceptions().until {
          createConnection("").use { connection -> connection.isValid(5) }
        }
      }
    }
      .apply {
        withDatabaseName(TEST_DATABASE)
        withPassword(TEST_PASSWORD)
        withLogConsumer(Slf4jLogConsumer(LoggerFactory.getLogger(OracleLiquibaseProvisioningITest::class.java)))
      }

  }
}
