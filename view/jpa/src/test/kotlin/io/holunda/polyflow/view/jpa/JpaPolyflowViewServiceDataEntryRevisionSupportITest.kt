package io.holunda.polyflow.view.jpa

import com.fasterxml.jackson.databind.ObjectMapper
import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.polyflow.view.query.RevisionValue
import io.holunda.camunda.taskpool.api.business.AuthorizationChange.Companion.addGroup
import io.holunda.camunda.taskpool.api.business.AuthorizationChange.Companion.addUser
import io.holunda.camunda.taskpool.api.business.DataEntryCreatedEvent
import io.holunda.camunda.taskpool.api.business.DataEntryUpdatedEvent
import io.holunda.camunda.taskpool.api.business.Modification
import io.holunda.camunda.taskpool.api.business.ProcessingType
import io.holunda.camunda.variable.serializer.serialize
import io.holunda.polyflow.view.auth.User
import io.holunda.polyflow.view.jpa.data.DataEntryId
import io.holunda.polyflow.view.jpa.data.DataEntryRepository
import io.holunda.polyflow.view.jpa.itest.TestApplication
import io.holunda.polyflow.view.query.data.DataEntriesForUserQuery
import io.holunda.polyflow.view.query.data.DataEntriesQuery
import io.holunda.polyflow.view.query.data.DataEntriesQueryResult
import jakarta.transaction.Transactional
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.eventhandling.GenericEventMessage
import org.axonframework.messaging.core.unitofwork.UnitOfWorkFactory
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.core.annotation.AnnotationMessageTypeResolver
import org.axonframework.messaging.queryhandling.gateway.QueryGateway
import org.axonframework.eventsourcing.eventstore.EventStore
import io.holunda.polyflow.view.DataEntryQueryClient
import io.holunda.polyflow.view.query.RevisionQueryParameters
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.*
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private val logger = KotlinLogging.logger {}

@SpringBootTest(
  classes = [TestApplication::class],
  properties = [
    "axon-gateway.query.type=revision-aware",
    "axon-gateway.query.revision-aware.default-query-timeout=10",
    "polyflow.view.jpa.data-entry-filters.exclude=secret"
  ]
)
@Transactional
@ActiveProfiles("itest-tc-mariadb")
internal class JpaPolyflowViewServiceDataEntryRevisionSupportITest {

  lateinit var executorService: ExecutorService

  @Autowired
  lateinit var dbCleaner: DbCleaner

  @Autowired
  lateinit var queryGateway: QueryGateway

  @Autowired
  lateinit var eventStore: EventStore

  @Autowired
  lateinit var unitOfWorkFactory: UnitOfWorkFactory

  @Autowired
  lateinit var objectMapper: ObjectMapper

  @Autowired
  lateinit var dataEntryRepository: DataEntryRepository

  private val id = UUID.randomUUID().toString()
  private val now = Instant.now()
  private val payload = mapOf(
    "key" to "value",
    "key-int" to 1,
    "secret" to "very-secret",
    "complex" to Pojo(
      attribute1 = "value",
      attribute2 = Date.from(now)
    )
  )

  @BeforeEach
  fun `ingest events`() {

    executorService = Executors.newFixedThreadPool(2)

    publishEvent(
        DataEntryCreatedEvent(
          entryType = "io.polyflow.test",
          entryId = id,
          type = "Test",
          applicationName = "test-application",
          name = "Test Entry 1",
          state = ProcessingType.IN_PROGRESS.of("In progress"),
          payload = serialize(payload = payload, mapper = objectMapper),
          authorizations = listOf(
            addUser("kermit"),
            addGroup("muppets")
          ),
          createModification = Modification(
            time = OffsetDateTime.ofInstant(now, ZoneOffset.UTC),
            username = "kermit",
            log = "Created",
            logNotes = "Created the entry"
          )
        ),
        RevisionValue(revision = 1).toMetaData()
    )

    awaitProjectionRevision(1)

    send_event_update_with_revision(2)

    awaitProjectionRevision(2)
  }

  private fun awaitProjectionRevision(revision: Long) {
    await().atMost(3, TimeUnit.SECONDS).untilAsserted {
      assertThat(dataEntryRepository.findById(DataEntryId(entryType = "io.polyflow.test", entryId = id)))
        .hasValueSatisfying { entry -> assertThat(entry.revision).isEqualTo(revision) }
    }
  }

  @AfterEach
  fun `cleanup projection`() {
    dbCleaner.cleanup()
    executorService.shutdown()
  }

  @Test
  fun `should find the entry filter by receiving the event after the query`() {

    val user = User("kermit", setOf("muppets"))
    val filters = listOf("key-int=1")
    val query = DataEntriesQuery(filters = filters)
    val revisionValue = RevisionValue(revision = 3)

    val subscription = DataEntryQueryClient(queryGateway).query(query, RevisionQueryParameters(revisionValue.revision))

    // subscription in one thread
    val queryResult = executorService.submit(Callable {
      subscription.handle { dataEntriesQueryResult, throwable ->
        if (throwable == null) {
          dataEntriesQueryResult.elements
        } else {
          logger.warn { "Requested entries for user $user with filter $filters and rev. $revisionValue were not found" }
          emptyList()
        }
      }.join()
    })

    // wait a second
    Thread.sleep(2000)

    // submission of the event in another thread
    executorService.submit {
      send_event_update_with_revision(3)
    }

    val result = queryResult.get()
    assertThat(result).isNotEmpty
    assertThat(result[0].name).isEqualTo("Test Entry 3")
  }

  @Test
  fun `should not find the entry filtered by the gateway`() {

    val user = User("kermit", setOf("muppets"))
    val filters = listOf("key-int=1")
    val query = DataEntriesForUserQuery(user = user, filters = filters)
    val revisionValue = RevisionValue(revision = 3)

    val subscription = DataEntryQueryClient(queryGateway).query(query, RevisionQueryParameters(revisionValue.revision))

    // subscription in one thread
    val queryResult = executorService.submit(Callable {
      subscription.handle { dataEntriesQueryResult, throwable ->
        if (throwable == null) {
          dataEntriesQueryResult.elements
        } else {
          logger.warn { "Requested entries for user $user with filter $filters and rev. $revisionValue were not found" }
          emptyList()
        }
      }.join()
    })

    val result = queryResult.get()
    assertThat(result).isEmpty()
  }

  @Test
  fun `should not find the entry because of the path filter exclude`() {

    val user = User("kermit", setOf("muppets"))
    val filters = listOf("secret=very-secret")
    val query = DataEntriesForUserQuery(user = user, filters = filters)
    val revisionValue = RevisionValue(revision = 1)

    val subscription = DataEntryQueryClient(queryGateway).query(query, RevisionQueryParameters(revisionValue.revision))

    // subscription in one thread
    val queryResult = executorService.submit(Callable {
      subscription.handle { dataEntriesQueryResult, throwable ->
        if (throwable == null) {
          dataEntriesQueryResult.elements
        } else {
          logger.warn { "Requested entries for user $user with filter $filters and rev. $revisionValue were not found" }
          emptyList()
        }
      }.join()
    })

    val result = queryResult.get()
    assertThat(result).isEmpty()
  }


  fun send_event_update_with_revision(revision: Long) {
    publishEvent(
        DataEntryUpdatedEvent(
          entryType = "io.polyflow.test",
          entryId = id,
          type = "Test",
          applicationName = "test-application",
          name = "Test Entry $revision",
          state = ProcessingType.IN_PROGRESS.of("In review"),
          payload = serialize(payload = payload, mapper = objectMapper),
          authorizations = listOf(),
          updateModification = Modification(
            time = OffsetDateTime.ofInstant(now, ZoneOffset.UTC).plus(10 + revision, ChronoUnit.SECONDS),
            username = "ironman",
            log = "Updated",
            logNotes = "Updated the entry"
          )
        ),
        RevisionValue(revision = revision).toMetaData()
    )
  }
  private fun publishEvent(payload: Any, metadata: Metadata) {
    val message = GenericEventMessage(AnnotationMessageTypeResolver().resolveOrThrow(payload), payload,
      metadata.mapValues { requireNotNull(it.value) })
    unitOfWorkFactory.create().executeWithResult { context -> eventStore.publish(context, message) }.get(5, TimeUnit.SECONDS)
  }

}
