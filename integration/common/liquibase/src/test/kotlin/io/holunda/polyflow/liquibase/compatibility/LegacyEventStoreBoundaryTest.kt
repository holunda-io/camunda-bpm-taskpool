package io.holunda.polyflow.liquibase.compatibility

import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.common.function.ThrowingFunction
import org.axonframework.common.tx.TransactionalExecutor
import org.axonframework.eventsourcing.eventstore.EventTypeResolver
import org.axonframework.eventsourcing.eventstore.SourcingCondition
import org.axonframework.eventsourcing.eventstore.jpa.AggregateBasedJpaEventStorageEngine
import org.axonframework.eventsourcing.eventstore.jpa.AggregateEventEntry
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.core.unitofwork.transaction.TransactionalExecutorProvider
import org.axonframework.messaging.eventhandling.conversion.EventConverter
import org.axonframework.messaging.eventstreaming.EventCriteria
import org.h2.tools.RunScript
import org.hibernate.cfg.Configuration
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyNoInteractions
import java.sql.DriverManager
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal class LegacyEventStoreBoundaryTest {
  @Test
  fun `native JPA reader cannot source the retained Axon 4 baseline without mapping`() {
    val url = "jdbc:h2:mem:${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
    DriverManager.getConnection(url, "sa", "").use { connection ->
      javaClass.getResourceAsStream("/db/changelog/polyflow/baseline/liquibase.h2.axonframework-4-core.sql")!!
        .reader().use { RunScript.execute(connection, it) }
      connection.createStatement().use { statement ->
        statement.executeUpdate("insert into DOMAIN_EVENT_ENTRY " +
          "(GLOBAL_INDEX, EVENT_IDENTIFIER, META_DATA, PAYLOAD, PAYLOAD_REVISION, PAYLOAD_TYPE, TIME_STAMP, AGGREGATE_IDENTIFIER, SEQUENCE_NUMBER, TYPE) " +
          "values (1, 'historic-event', stringtoutf8('{}'), stringtoutf8('{}'), null, " +
          "'io.holunda.camunda.taskpool.api.task.ProcessDefinitionRegisteredEvent', '2020-01-01T00:00:00Z', 'definition-id', 0, 'definition')")
      }
      Configuration().addAnnotatedClass(AggregateEventEntry::class.java)
        .setProperty("hibernate.connection.url", url)
        .setProperty("hibernate.connection.username", "sa")
        .setProperty("hibernate.hbm2ddl.auto", "none")
        .buildSessionFactory().use { factory ->
          val executor = object : TransactionalExecutor<EntityManager> {
            override fun <R : Any> apply(function: ThrowingFunction<EntityManager, R, Exception>): CompletableFuture<R> =
              factory.createEntityManager().use { em ->
                em.transaction.begin()
                try {
                  val result = function.apply(em)
                  em.transaction.commit()
                  CompletableFuture.completedFuture(result)
                } catch (failure: Exception) {
                  if (em.transaction.isActive) em.transaction.rollback()
                  CompletableFuture.failedFuture(failure)
                }
              }
          }
          val provider = object : TransactionalExecutorProvider<EntityManager> {
            override fun findTransactionalExecutor(processingContext: ProcessingContext?): TransactionalExecutor<EntityManager> = executor
          }
          val converter: EventConverter = mock()
          val engine = AggregateBasedJpaEventStorageEngine(provider, converter) { it }
          val stream = engine.source(SourcingCondition.conditionFor(EventCriteria.havingTags("definition", "definition-id")))
          try {
            assertThatThrownBy { stream.reduce(0) { count, _ -> requireNotNull(count) + 1 }.get(5, TimeUnit.SECONDS) }
              .hasStackTraceContaining("AGGREGATEEVENTENTRY").hasStackTraceContaining("not found")
            verifyNoInteractions(converter)
          } finally { stream.close() }
        }
      connection.createStatement().use { statement ->
        statement.executeQuery("select EVENT_IDENTIFIER, PAYLOAD_REVISION, SEQUENCE_NUMBER from DOMAIN_EVENT_ENTRY").use { rows ->
          assertThat(rows.next()).isTrue()
          assertThat(rows.getString(1)).isEqualTo("historic-event")
          assertThat(rows.getString(2)).isNull()
          assertThat(rows.getLong(3)).isZero()
          assertThat(rows.next()).isFalse()
        }
      }
      connection.createStatement().use { it.execute("drop all objects") }
    }
  }

  @Test
  fun `native version resolver distinguishes missing revisions from explicit versions`() {
    val type = "io.holunda.camunda.taskpool.api.task.ProcessDefinitionRegisteredEvent"
    for (revision in listOf(null, "")) {
      val resolved = EventTypeResolver.DEFAULT.resolve(type, revision)
      assertThat(resolved.version()).isEqualTo("0.0.0")
      assertThat(resolved.qualifiedName().toString()).isEqualTo(type)
    }
    for (revision in listOf("0", "1", "2", "future")) {
      assertThat(EventTypeResolver.DEFAULT.resolve(type, revision).version()).isEqualTo(revision)
    }
  }
}
