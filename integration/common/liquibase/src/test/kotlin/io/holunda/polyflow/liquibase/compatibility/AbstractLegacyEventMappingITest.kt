package io.holunda.polyflow.liquibase.compatibility

import io.holunda.polyflow.liquibase.AbstractLiquibaseTestFixture
import io.holunda.polyflow.liquibase.CORE_DATABASE
import org.junit.jupiter.api.Test

internal abstract class AbstractLegacyEventMappingITest(private val fixture: AbstractLiquibaseTestFixture, private val db: String) {
  @Test
  fun `native engine uses mapped legacy rows and rejects stale appends`() = fixture.withApplication(CORE_DATABASE, "core") { jdbc ->
    LegacyEventMappingAssertions.verify(requireNotNull(jdbc.dataSource), db)
  }

  @Test
  fun `historic process definition routes to native handler after mapped read`() = fixture.withApplication(CORE_DATABASE, "core") { jdbc ->
    LegacyEventMappingAssertions.verify(requireNotNull(jdbc.dataSource), db, compatibility = true)
  }
}
