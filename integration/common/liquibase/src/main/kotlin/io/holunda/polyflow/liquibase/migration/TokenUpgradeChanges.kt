package io.holunda.polyflow.liquibase.migration

import liquibase.change.custom.CustomTaskChange
import liquibase.database.Database
import liquibase.database.jvm.JdbcConnection
import liquibase.exception.CustomChangeException
import liquibase.exception.CustomPreconditionErrorException
import liquibase.exception.CustomPreconditionFailedException
import liquibase.exception.ValidationErrors
import liquibase.precondition.CustomPrecondition
import liquibase.resource.ResourceAccessor
import java.sql.Connection

/**
 * Common explicit operator acknowledgement for offline token changes.
 */
abstract class OfflineTokenUpgradeChange : CustomTaskChange {
  private var stopped = false

  /**
   * Accepts the explicit processors-stopped changelog parameter.
   */
  fun setProcessorsStopped(value: String) {
    stopped = value == "true"
  }

  override fun setUp() = Unit
  override fun setFileOpener(resourceAccessor: ResourceAccessor) = Unit
  override fun validate(database: Database): ValidationErrors = ValidationErrors().also {
    if (!stopped) it.addError("Set polyflow.axon5.tokens.processors-stopped=true only after stopping all processors and releasing claims.")
  }

  protected fun checkedPlan(database: Database): TokenUpgradePlan {
    check(stopped) { "Offline processors-stopped acknowledgement is required." }
    val plan = TokenStoreUpgrade.plan(jdbc(database), database.defaultSchemaName ?: jdbc(database).schema)
    if (plan.problems.isNotEmpty()) throw CustomChangeException(
      "Token upgrade blocked (${plan.problems.size} problems): " + plan.problems.take(50).joinToString("; "))
    return plan
  }
}

/**
 * Validates every token and segment topology before token-schema DDL starts.
 */
class ValidateTokenUpgrade : OfflineTokenUpgradeChange() {
  override fun execute(database: Database) {
    checkedPlan(database)
  }

  override fun getConfirmationMessage(): String = "Validated offline JSON token upgrade."
}

/**
 * Populates masks and canonical type names without modifying payloads or positions.
 * Liquibase owns transaction boundaries; all processors must remain stopped.
 */
class PopulateTokenMasks : OfflineTokenUpgradeChange() {
  override fun execute(database: Database) {
    val plan = checkedPlan(database)
    check(plan.maskColumnPresent) { "MASK must exist before population." }
    val connection = jdbc(database)
    val table = requireNotNull(JdbcTokenTable.find(connection, database.defaultSchemaName ?: connection.schema))
    for (row in plan.assignments) {
      if (row.previousMask == row.mask && row.previousType == row.targetType) continue
      val typeCondition = if (row.previousType == null) "${table.column("TOKEN_TYPE")} is null" else "${table.column("TOKEN_TYPE")} = ?"
      val maskCondition = if (row.previousMask == null) "${table.column("MASK")} is null" else "${table.column("MASK")} = ?"
      val sql = "update ${table.qualifiedName} set ${table.column("MASK")} = ?, ${table.column("TOKEN_TYPE")} = ? " +
        "where ${table.column("PROCESSOR_NAME")} = ? and ${table.column("SEGMENT")} = ? " +
        "and ${table.column("TIMESTAMP")} = ? and ${table.column("OWNER")} is null and $typeCondition and $maskCondition"
      connection.prepareStatement(sql).use { statement ->
        statement.setInt(1, row.mask)
        statement.setString(2, row.targetType)
        statement.setString(3, row.processorName)
        statement.setInt(4, row.segment)
        statement.setString(5, row.expectedTimestamp)
        var parameter = 6
        row.previousType?.let { statement.setString(parameter++, it) }
        row.previousMask?.let { statement.setInt(parameter, it) }
        check(statement.executeUpdate() == 1) { "Token row changed during upgrade: ${row.processorName}[${row.segment}]." }
      }
    }
  }

  override fun getConfirmationMessage(): String = "Populated token masks and canonical type names; payload bytes retained."
}

/**
 * Allows the final constraint step to skip an already non-null MASK column on retry.
 */
class TokenMaskIsNullable : CustomPrecondition {
  override fun check(database: Database) {
    val connection = jdbc(database)
    val table = JdbcTokenTable.find(connection, database.defaultSchemaName ?: connection.schema)
      ?: throw CustomPreconditionErrorException("TOKEN_ENTRY is missing.")
    if ("MASK" !in table.columns) throw CustomPreconditionErrorException("MASK is missing.")
    if (!table.maskNullable) throw CustomPreconditionFailedException("MASK is already non-null.")
  }
}

private fun jdbc(database: Database): Connection = (database.connection as JdbcConnection).underlyingConnection
