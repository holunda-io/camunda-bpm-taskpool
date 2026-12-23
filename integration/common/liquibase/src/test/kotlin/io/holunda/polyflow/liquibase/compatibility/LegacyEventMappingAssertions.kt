package io.holunda.polyflow.liquibase.compatibility

import com.fasterxml.jackson.databind.module.SimpleModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.holunda.camunda.taskpool.api.process.definition.ProcessDefinitionRegisteredEvent
import io.holunda.camunda.taskpool.compatibility.ProcessDefinitionCompatibilityStorageEngine
import org.axonframework.eventsourcing.eventstore.EventStorageEngine
import org.axonframework.messaging.core.Message
import org.axonframework.messaging.core.MessageTypeResolver
import org.axonframework.messaging.core.annotation.HandlerDefinition
import org.axonframework.messaging.core.annotation.ParameterResolverFactory
import org.axonframework.messaging.core.unitofwork.UnitOfWorkFactory
import org.axonframework.messaging.eventhandling.annotation.AnnotatedEventHandlingComponent
import org.axonframework.messaging.eventhandling.annotation.EventHandler
import org.camunda.bpm.engine.variable.VariableMap
import org.camunda.bpm.engine.variable.impl.VariableMapImpl
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.axonframework.common.function.ThrowingFunction
import org.axonframework.common.tx.TransactionalExecutor
import org.axonframework.eventsourcing.eventstore.AggregateBasedConsistencyMarker
import org.axonframework.eventsourcing.eventstore.AppendCondition
import org.axonframework.eventsourcing.eventstore.ConsistencyMarker
import org.axonframework.eventsourcing.eventstore.GenericTaggedEventMessage
import org.axonframework.eventsourcing.eventstore.SourcingCondition
import org.axonframework.eventsourcing.eventstore.jpa.AggregateBasedJpaEventStorageEngine
import org.axonframework.eventsourcing.eventstore.jpa.AggregateEventEntry
import org.axonframework.messaging.core.MessageStream
import org.axonframework.messaging.eventhandling.EventMessage
import org.axonframework.messaging.core.LegacyResources
import org.axonframework.messaging.core.MessageType
import org.axonframework.messaging.core.configuration.MessagingConfigurer
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.core.unitofwork.transaction.TransactionalExecutorProvider
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.eventhandling.conversion.EventConverter
import org.axonframework.messaging.eventhandling.processing.streaming.token.GapAwareTrackingToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.TrackingToken
import org.axonframework.messaging.eventstreaming.EventCriteria
import org.axonframework.messaging.eventstreaming.StreamingCondition
import org.axonframework.messaging.eventstreaming.Tag
import org.hibernate.cfg.Configuration
import java.io.ByteArrayInputStream
import java.time.Instant
import java.util.Properties
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

internal object LegacyEventMappingAssertions {
  fun verify(dataSource: DataSource, db: String, compatibility: Boolean = false) {
    val table = if (db == "mariadb") "domain_event_entry" else "DOMAIN_EVENT_ENTRY"
    val historicPayload = if (compatibility) """{"processDefinitionId":"legacy-mapping-id","processDefinitionKey":"key",
      "processDefinitionVersion":1,"applicationName":"legacy","processName":"Historic definition",
      "processVersionTag":null,"processDescription":null,"formKey":null,"startableFromTasklist":false,
      "candidateStarterUsers":[],"candidateStarterGroups":[]}""".toByteArray() else "{\"historic\":true}".toByteArray()
    val historicType = "io.holunda.camunda.taskpool.api.task.ProcessDefinitionRegisteredEvent"
    val metadata = "{\"trace\":\"from-axon4\"}".toByteArray()
    val timestamp = Instant.parse("2020-01-02T03:04:05Z")
    val globalIndex = dataSource.connection.use { connection ->
      connection.autoCommit = false
      val index = if (db == "mariadb") null else connection.createStatement().use { statement ->
        val sql = when (db) {
          "oracle" -> "select DOMAIN_EVENT_ENTRY_SEQ.nextval from dual"
          "postgres" -> "select nextval('DOMAIN_EVENT_ENTRY_SEQ')"
          else -> "select next value for DOMAIN_EVENT_ENTRY_SEQ"
        }
        statement.executeQuery(sql).use { it.next(); it.getLong(1) }
      }
      val indexColumn = if (index == null) "" else "GLOBAL_INDEX,"
      val indexValue = if (index == null) "" else "$index,"
      connection.prepareStatement("insert into $table (${indexColumn}EVENT_IDENTIFIER, META_DATA, PAYLOAD, PAYLOAD_REVISION, PAYLOAD_TYPE, TIME_STAMP, AGGREGATE_IDENTIFIER, SEQUENCE_NUMBER, TYPE) " +
        "values (${indexValue}'legacy-mapping-event', ?, ?, null, ?, ?, 'legacy-mapping-id', 0, 'definition')").use { statement ->
        for ((parameter, bytes) in listOf(1 to metadata, 2 to historicPayload)) {
          if (db == "postgres") statement.setBlob(parameter, ByteArrayInputStream(bytes), bytes.size.toLong())
          else statement.setBinaryStream(parameter, ByteArrayInputStream(bytes), bytes.size.toLong())
        }
        statement.setString(3, historicType)
        statement.setString(4, timestamp.toString())
        statement.executeUpdate()
      }
      connection.commit()
      index ?: connection.createStatement().use { statement ->
        statement.executeQuery("select GLOBAL_INDEX from $table where EVENT_IDENTIFIER = 'legacy-mapping-event'").use { it.next(); it.getLong(1) }
      }
    }
    val configuration = MessagingConfigurer.create().build()
    configuration.start()
    try {
      Configuration().addResource("META-INF/polyflow/axon4-event-store-$db.orm.xml")
        .addAnnotatedClass(AggregateEventEntry::class.java)
        .addProperties(Properties().apply { put("hibernate.connection.datasource", dataSource) })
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
          val nativeEngine = AggregateBasedJpaEventStorageEngine(provider, configuration.getComponent(EventConverter::class.java)) { it }
          val engine: EventStorageEngine = if (compatibility) ProcessDefinitionCompatibilityStorageEngine(nativeEngine,
            jacksonObjectMapper().registerModule(SimpleModule().apply {
              addAbstractTypeMapping(VariableMap::class.java, VariableMapImpl::class.java)
            })) else nativeEngine
          val criteria = EventCriteria.havingTags("definition", "legacy-mapping-id").let {
            if (compatibility) it.andBeingOneOfTypes(ProcessDefinitionCompatibilityStorageEngine.CURRENT_NAME) else it
          }
          val source = engine.source(SourcingCondition.conditionFor(criteria))
          val entries = try {
            source.reduce(mutableListOf<MessageStream.Entry<EventMessage>>()) { accumulated, entry ->
              requireNotNull(accumulated).apply { add(entry) }
            }.get(5, TimeUnit.SECONDS)
          } finally { source.close() }
          val completedEntries = requireNotNull(entries)
          val initial = completedEntries.first()
          val sourceMarker = requireNotNull(completedEntries.last().getResource(ConsistencyMarker.RESOURCE_KEY))
          assertThat(sourceMarker.position()).isEqualTo(AggregateBasedConsistencyMarker("legacy-mapping-id", 0).position())
          val historic = initial.message()
          assertThat(historic.identifier()).isEqualTo("legacy-mapping-event")
          if (compatibility) {
            assertThat(historic.type().name()).isEqualTo(ProcessDefinitionCompatibilityStorageEngine.CURRENT_NAME)
            assertThat(historic.type().version()).isEqualTo("2")
            assertThat(initial.getResource(ProcessDefinitionCompatibilityStorageEngine.ORIGINAL_MESSAGE_TYPE))
              .isEqualTo(MessageType(historicType, "0.0.0"))
            val target = RecordingDefinitionHandler()
            val handler = AnnotatedEventHandlingComponent(target,
              configuration.getComponent(ParameterResolverFactory::class.java), configuration.getComponent(HandlerDefinition::class.java),
              configuration.getComponent(MessageTypeResolver::class.java), configuration.getComponent(EventConverter::class.java))
            configuration.getComponent(UnitOfWorkFactory::class.java).create().executeWithResult { context ->
              handler.handle(historic, Message.addToContext(context, historic)).asCompletableFuture().thenApply { Unit }
            }.get(5, TimeUnit.SECONDS)
            assertThat(target.events).hasSize(1)
            assertThat(target.events.single().processDefinitionId).isEqualTo("legacy-mapping-id")
            assertThat(target.events.single().payload).isEmpty()
          } else {
            assertThat(historic.type().name()).isEqualTo(historicType)
            assertThat(historic.type().version()).isEqualTo("0.0.0")
            assertThat(historic.payloadAs(ByteArray::class.java)).isEqualTo(historicPayload)
          }
          assertThat(historic.metadata()["trace"]).isEqualTo("from-axon4")
          assertThat(historic.timestamp()).isEqualTo(timestamp)
          assertThat(initial.getResource(LegacyResources.AGGREGATE_IDENTIFIER_KEY)).isEqualTo("legacy-mapping-id")
          assertThat(initial.getResource(LegacyResources.AGGREGATE_SEQUENCE_NUMBER_KEY)).isEqualTo(0L)
          assertThat(initial.getResource(LegacyResources.AGGREGATE_TYPE_KEY)).isEqualTo("definition")

          val read = engine.stream(StreamingCondition.conditionFor(engine.firstToken().get(5, TimeUnit.SECONDS), criteria))
          val tracked = try { read.next().orElseThrow() } finally { read.close() }
          assertThat(tracked.message().identifier()).isEqualTo(historic.identifier())
          val token = tracked.getResource(TrackingToken.RESOURCE_KEY) as GapAwareTrackingToken
          assertThat(token.index).isEqualTo(globalIndex)
          val condition = AppendCondition.withCriteria(criteria).withMarker(sourceMarker)
          fun event(id: String) = GenericTaggedEventMessage(
            GenericEventMessage(id, MessageType(if (compatibility) ProcessDefinitionCompatibilityStorageEngine.CURRENT_NAME else historicType, "2"), "{\"current\":true}".toByteArray(), mapOf("trace" to "new"), timestamp.plusSeconds(1)),
            setOf(Tag("definition", "legacy-mapping-id")))
          val transaction = engine.appendEvents(condition, null, listOf(event("mapped-new-event"))).get(5, TimeUnit.SECONDS)
          val marker = transaction.commit().get(5, TimeUnit.SECONDS)
          assertThat((marker as ConsistencyMarker).position()).isEqualTo(AggregateBasedConsistencyMarker("legacy-mapping-id", 1).position())
          assertThatThrownBy { engine.appendEvents(condition, null, listOf(event("stale-mapping-event"))).get(5, TimeUnit.SECONDS) }
            .satisfies(java.util.function.Consumer<Throwable> { failure ->
              assertThat(failure.stackTraceToString().uppercase()).contains("UK_DOMAIN_EVENT_AGG_SEQ")
            })
          val resumed = engine.stream(StreamingCondition.startingFrom(token))
          try {
            val next = resumed.next().orElseThrow()
            assertThat(next.message().identifier()).isEqualTo("mapped-new-event")
            assertThat(next.getResource(LegacyResources.AGGREGATE_SEQUENCE_NUMBER_KEY)).isEqualTo(1L)
            assertThat((next.getResource(TrackingToken.RESOURCE_KEY) as GapAwareTrackingToken).index).isGreaterThan(globalIndex)
          } finally { resumed.close() }
          executor.apply { em ->
            val original = em.find(AggregateEventEntry::class.java, globalIndex)
            assertThat(original.payload()).isEqualTo(historicPayload)
            assertThat(original.metadata()).isEqualTo(metadata)
            true
          }.get(5, TimeUnit.SECONDS)
          dataSource.connection.use { connection ->
            connection.autoCommit = false
            connection.createStatement().use { statement ->
              statement.executeQuery("select PAYLOAD_REVISION, PAYLOAD_TYPE, TIME_STAMP from $table where EVENT_IDENTIFIER = 'legacy-mapping-event'").use { rows ->
                assertThat(rows.next()).isTrue()
                assertThat(rows.getString(1)).isNull()
                assertThat(rows.getString(2)).isEqualTo(historicType)
                assertThat(rows.getString(3)).isEqualTo(timestamp.toString())
              }
              statement.executeQuery("select count(*) from $table where AGGREGATE_IDENTIFIER = 'legacy-mapping-id'").use {
                it.next(); assertThat(it.getInt(1)).isEqualTo(2)
              }
            }
            connection.commit()
          }
        }
    } finally {
      configuration.shutdown()
      dataSource.connection.use { connection ->
        connection.createStatement().use { it.executeUpdate("delete from $table where AGGREGATE_IDENTIFIER = 'legacy-mapping-id'") }
      }
    }
  }

  private class RecordingDefinitionHandler {
    val events = mutableListOf<ProcessDefinitionRegisteredEvent>()

    @EventHandler
    fun on(event: ProcessDefinitionRegisteredEvent) {
      events += event
    }
  }
}
