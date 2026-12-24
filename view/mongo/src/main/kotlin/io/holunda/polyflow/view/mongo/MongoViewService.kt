package io.holunda.polyflow.view.mongo

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.camunda.taskpool.api.business.*
import io.holunda.camunda.taskpool.api.task.*
import io.holunda.polyflow.view.*
import io.holunda.polyflow.view.filter.toCriteria
import io.holunda.polyflow.view.mongo.data.DataEntryChangeTracker
import io.holunda.polyflow.view.mongo.data.DataEntryRepository
import io.holunda.polyflow.view.mongo.data.dataEntry
import io.holunda.polyflow.view.mongo.task.*
import io.holunda.polyflow.view.query.FilterQuery
import io.holunda.polyflow.view.query.data.*
import io.holunda.polyflow.view.query.task.*
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.axonframework.common.configuration.Configuration as AxonConfiguration
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.eventhandling.processing.streaming.StreamingEventProcessor
import org.axonframework.messaging.eventhandling.annotation.EventHandler
import org.axonframework.messaging.core.annotation.Namespace
import org.axonframework.messaging.queryhandling.QueryUpdateEmitter
import org.axonframework.messaging.queryhandling.annotation.QueryHandler
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import reactor.core.Disposable
import reactor.core.publisher.Mono
import reactor.kotlin.core.publisher.switchIfEmpty
import reactor.kotlin.core.publisher.toMono
import reactor.util.retry.Retry
import java.time.Clock
import java.time.Duration
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Configuration class for conditionally creating the MongoViewService.
 */
@Configuration
class MongoViewServiceConfiguration {

  /**
   * Produces the mongoViewService bean if no bean of the type exists.
   */
  @Bean
  @ConditionalOnMissingBean
  fun mongoViewService(
    properties: TaskPoolMongoViewProperties,
    taskRepository: TaskRepository,
    dataEntryRepository: DataEntryRepository,
    taskWithDataEntriesRepository: TaskWithDataEntriesRepository,
    @Autowired(required = false)
    taskChangeTracker: TaskChangeTracker?,
    @Autowired(required = false)
    dataEntryChangeTracker: DataEntryChangeTracker?,
    queryUpdateEmitter: QueryUpdateEmitter,
    configuration: AxonConfiguration,
    clock: Clock
  ) = MongoViewService(
    properties,
    taskRepository,
    dataEntryRepository,
    taskWithDataEntriesRepository,
    taskChangeTracker,
    dataEntryChangeTracker,
    queryUpdateEmitter,
    configuration,
    clock
  )
}

private val logger = KotlinLogging.logger {}

/**
 * Mongo-based projection.
 */
@ComponentLike
@Namespace(MongoViewService.PROCESSING_GROUP)
class MongoViewService(
  private val properties: TaskPoolMongoViewProperties,
  private val taskRepository: TaskRepository,
  private val dataEntryRepository: DataEntryRepository,
  private val taskWithDataEntriesRepository: TaskWithDataEntriesRepository,
  @Autowired(required = false)
  private val taskChangeTracker: TaskChangeTracker?,
  @Autowired(required = false)
  private val dataEntryChangeTracker: DataEntryChangeTracker?,
  private val queryUpdateEmitter: QueryUpdateEmitter,
  private val configuration: AxonConfiguration,
  private val clock: Clock
) : ReactiveTaskApi, ReactiveDataEntryApi {

  /**
   * Processing group.
   */
  companion object {
    const val PROCESSING_GROUP = "io.holunda.camunda.taskpool.view.mongo.service"
  }

  private var taskCountByApplicationSubscription: Disposable? = null
  private var taskUpdateSubscription: Disposable? = null
  private var dataEntryUpdateSubscription: Disposable? = null
  private var taskWithDataEntriesUpdateSubscription: Disposable? = null

  /**
   * Register for change stream.
   */
  @PostConstruct
  fun trackChanges() {
    if (properties.changeTrackingMode == ChangeTrackingMode.CHANGE_STREAM) {

      requireNotNull(taskChangeTracker) { "Task change tracker must not be null if tracking mode is set to ${ChangeTrackingMode.CHANGE_STREAM}" }
      requireNotNull(dataEntryChangeTracker) { "Data Entry change tracker must not be null if tracking mode is set to ${ChangeTrackingMode.CHANGE_STREAM}" }

      taskCountByApplicationSubscription = taskChangeTracker.trackTaskCountsByApplication()
        .subscribe { queryUpdateEmitter.emit(TaskCountByApplicationQuery::class.java, { true }, it) }
      taskUpdateSubscription = taskChangeTracker.trackTaskUpdates()
        .subscribe { queryUpdateEmitter.emit(TasksForUserQuery::class.java, { query -> query.applyFilter(it) }, it) }
      taskWithDataEntriesUpdateSubscription = taskChangeTracker.trackTaskWithDataEntriesUpdates()
        .subscribe { queryUpdateEmitter.emit(TasksWithDataEntriesForUserQuery::class.java, { query -> query.applyFilter(it) }, it) }
      dataEntryUpdateSubscription = dataEntryChangeTracker.trackDataEntryUpdates()
        .subscribe { queryUpdateEmitter.emit(DataEntriesForUserQuery::class.java, { query -> query.applyFilter(it) }, it) }
    }
  }

  /**
   * Unregister for change stream.
   */
  @PreDestroy
  fun stopTracking() {
    if (properties.changeTrackingMode == ChangeTrackingMode.CHANGE_STREAM) {
      taskCountByApplicationSubscription?.dispose()
      taskUpdateSubscription?.dispose()
      taskWithDataEntriesUpdateSubscription?.dispose()
      dataEntryUpdateSubscription?.dispose()
    }
  }

  /**
   * Retrieves a list of all data entries for current user.
   */
  @QueryHandler
  override fun query(query: DataEntriesForUserQuery, metaData: Metadata): CompletableFuture<DataEntriesQueryResult> =
    (if (query.involvementsOnly)
      dataEntryRepository
        .findAllForUserWithInvolvement(
          username = query.user.username,
          groupNames = query.user.groups
        )
    else dataEntryRepository.findAllForUser(username = query.user.username, groupNames = query.user.groups))
      .map { it.dataEntry() }
      .collectList()
      .map { DataEntriesQueryResult(elements = it).slice(query) }
      .toFuture()

  /**
   * Retrieves a list of all data entries of given entry type and id.
   */
  @QueryHandler
  override fun query(query: DataEntryForIdentityQuery, metaData: Metadata): CompletableFuture<DataEntry> =
    dataEntryRepository
      .findNotDeletedById(dataIdentityString(entryType = query.entryType, entryId = query.entryId))
      .map { it.dataEntry() }
      .toFuture()

  /**
   * Retrieves a list of all data entries of given entry type (and optional id).
   */
  @QueryHandler
  override fun query(query: DataEntriesForDataEntryTypeQuery, metaData: Metadata): CompletableFuture<DataEntriesQueryResult> =
    dataEntryRepository
      .findAllByEntryType(query.entryType)
      .map { it.dataEntry() }
      .collectList()
      .map { DataEntriesQueryResult(elements = it) }
      .toFuture()

  /**
   * Retrieves a list of all data entries.
   */
  @QueryHandler
  override fun query(query: DataEntriesQuery, metaData: Metadata): CompletableFuture<DataEntriesQueryResult> =
    dataEntryRepository.findNotDeleted(sort(query.sort))
      .map { it.dataEntry() }
      .collectList()
      .map { DataEntriesQueryResult(elements = it) }
      .toFuture()

  /**
   * Retrieves a list of all user tasks for current user.
   */
  @QueryHandler
  override fun query(query: TasksForUserQuery): CompletableFuture<TaskQueryResult> =
    if (query.filters.isNotEmpty()) {
      this.taskWithDataEntriesRepository.findAllFilteredForUser(
        user = query.user,
        criteria = toCriteria(query.filters),
        pageable = PageRequest.of(query.page, query.size, sort(query.sort))
      ).map { it.task() }
    } else {
      taskRepository.findAllForUser(
        username = query.user.username,
        groupNames = query.user.groups
      ).map { it.task() }
    }.collectList()
      .map { TaskQueryResult(it) }
      .toFuture()

  /**
   * Retrieves a list of all tasks of a given process application.
   */
  @QueryHandler
  override fun query(query: TasksForApplicationQuery): CompletableFuture<TaskQueryResult> =
    taskRepository.findAllForApplication(
      applicationName = query.applicationName
    ).map { it.task() }
      .collectList()
      .map { TaskQueryResult(it) }
      .toFuture()

  /**
   * Retrieves a task for given task id.
   */
  @QueryHandler
  override fun query(query: TaskForIdQuery): CompletableFuture<Optional<Task>> {
    return taskRepository.findNotDeletedById(query.id).map { Optional.of(it.task()) }.defaultIfEmpty(Optional.empty()).toFuture()
  }

  /**
   * Retrieves a task for given task id.
   */
  @QueryHandler
  @Deprecated("Deprecated in favour of Optional-version of the same query.", replaceWith = ReplaceWith("MongoViewService.query(TaskForIdQuery)"))
  fun legacyQuery(query: TaskForIdQuery): CompletableFuture<Task?> {
    logger.warn { "You are using deprecated API, consider to switch to query(TaskForIdQuery): CompletableFuture<Optional<Task>>" }
    return query(query).toMono().map { it.orElse(null) }.toFuture()
  }

  /**
   * Retrieves a task with data entries for given task id.
   */
  @QueryHandler
  override fun query(query: TaskWithDataEntriesForIdQuery): CompletableFuture<Optional<TaskWithDataEntries>> {
    return taskRepository.findNotDeletedById(query.id).flatMap { tasksWithDataEntries(it.task()) }.map { Optional.of(it) }.defaultIfEmpty(Optional.empty())
      .toFuture()
  }

  /**
   * Retrieves a task with data entries for given task id.
   */
  @QueryHandler
  @Deprecated("Deprecated in favour of Optional-version of the same query.", replaceWith = ReplaceWith("MongoViewService.query(TaskWithDataEntriesForIdQuery)"))
  fun legacyQuery(query: TaskWithDataEntriesForIdQuery): CompletableFuture<TaskWithDataEntries?> {
    logger.warn { "You are using deprecated API, consider to switch to query(TaskForIdQuery): CompletableFuture<Optional<Task>>" }
    return query(query).toMono().map { it.orElse(null) }.toFuture()
  }


  /**
   * Retrieves a list of tasks with correlated data entries of given entry type (and optional id).
   */
  @QueryHandler
  override fun query(query: TasksWithDataEntriesForUserQuery): CompletableFuture<TasksWithDataEntriesQueryResult> =
    this.taskWithDataEntriesRepository.findAllFilteredForUser(
      user = query.user,
      criteria = toCriteria(query.filters),
      pageable = PageRequest.of(query.page, query.size, sort(query.sort))
    ).map { it.taskWithDataEntries() }
      .collectList()
      // FIXME: replace by mongo paging
      .map { TasksWithDataEntriesQueryResult(it).slice(query = query) }
      .toFuture()

  /**
   * Retrieves a task count for application.
   */
  @QueryHandler
  override fun query(query: TaskCountByApplicationQuery): CompletableFuture<List<ApplicationWithTaskCount>> =
    taskRepository.findTaskCountsByApplication().collectList().toFuture()

  /**
   * Delivers task created event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: TaskCreatedEngineEvent, metaData: Metadata) {
    logger.debug { "Task created $event received" }
    val task = task(event)
    taskRepository.save(task.taskDocument())
      .then(
        updateTaskForUserQuery(task)
          .and(updateTaskCountByApplicationQuery(task.sourceReference.applicationName))
      )
      .block()
  }

  /**
   * Delivers task assigned event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: TaskAssignedEngineEvent, metaData: Metadata) {
    logger.debug { "Task assigned $event received" }
    taskRepository.findNotDeletedById(event.id)
      .retryIfEmpty { "Cannot update task '${event.id}' because it does not exist in the database" }
      .flatMap {
        val resultingTask = task(event, it.task())
        taskRepository.save(resultingTask.taskDocument())
          .and(updateTaskForUserQuery(resultingTask))
      }
      .block()
  }

  /**
   * Delivers task completed event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: TaskCompletedEngineEvent, metaData: Metadata) {
    logger.debug { "Task completed $event received" }
    deleteTask(event.id, event.sourceReference.applicationName)
  }

  /**
   * Delivers task deleted event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: TaskDeletedEngineEvent, metaData: Metadata) {
    logger.debug { "Task deleted $event received" }
    deleteTask(event.id, event.sourceReference.applicationName)
  }

  private fun deleteTask(id: String, applicationName: String) {
    taskRepository.findNotDeletedById(id)
      .retryIfEmpty { "Cannot delete task '$id' because it does not exist in the database" }
      .map { it.copy(deleted = true, deleteTime = clock.instant()) }
      .flatMap { taskDocument ->
        if (properties.changeTrackingMode == ChangeTrackingMode.CHANGE_STREAM) {
          taskRepository.save(taskDocument)
        } else {
          taskRepository.delete(taskDocument)
            .then(
              updateTaskForUserQuery(taskDocument.task())
                .and(updateTaskCountByApplicationQuery(applicationName))
            )
        }
      }
      .block()
  }

  /**
   * Delivers task attribute changed event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: TaskAttributeUpdatedEngineEvent, metaData: Metadata) {
    logger.debug { "Task attributes updated $event received" }
    taskRepository.findNotDeletedById(event.id)
      .retryIfEmpty { "Cannot update task '${event.id}' because it does not exist in the database" }
      .flatMap {
        val resultingTask = task(event, it.task())
        taskRepository.save(resultingTask.taskDocument())
          .and(updateTaskForUserQuery(resultingTask))
      }
      .block()
  }

  /**
   * Delivers task group changed event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: TaskCandidateGroupChanged, metaData: Metadata) {
    logger.debug { "Task candidate groups changed $event received" }
    taskRepository.findNotDeletedById(event.id)
      .retryIfEmpty { "Cannot update task '${event.id}' because it does not exist in the database" }
      .flatMap {
        val resultingTask = task(event, it.task())
        taskRepository.save(resultingTask.taskDocument())
          .and(updateTaskForUserQuery(resultingTask))
      }
      .block()
  }

  /**
   * Delivers task user changed event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: TaskCandidateUserChanged, metaData: Metadata) {
    logger.debug { "Task user groups changed $event received" }
    taskRepository.findNotDeletedById(event.id)
      .retryIfEmpty { "Cannot update task '${event.id}' because it does not exist in the database" }
      .flatMap {
        val resultingTask = task(event, it.task())
        taskRepository.save(resultingTask.taskDocument())
          .and(updateTaskForUserQuery(resultingTask))
      }
      .block()
  }

  /**
   * Delivers data entry created event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryCreatedEvent, metaData: Metadata) {
    logger.debug { "Business data entry created $event" }
    dataEntryRepository.save(event.toDocument())
      .then(updateDataEntryQuery(QueryDataIdentity(entryType = event.entryType, entryId = event.entryId)))
      .block()
  }

  /**
   * Delivers data entry updated event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryUpdatedEvent, metaData: Metadata) {
    logger.debug { "Business data entry updated $event" }
    dataEntryRepository.findNotDeletedById(dataIdentityString(entryType = event.entryType, entryId = event.entryId))
      .map { oldEntry -> event.toDocument(oldEntry) }
      .switchIfEmpty { Mono.just(event.toDocument(null)) }
      .flatMap { dataEntryRepository.save(it) }
      .then(updateDataEntryQuery(QueryDataIdentity(entryType = event.entryType, entryId = event.entryId)))
      .block()
  }

  /**
   * Delivers data entry deleted event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryDeletedEvent, metaData: Metadata) {
    logger.debug { "Business data entry deleted $event" }
    deleteDataEntry(dataIdentityString(entryType = event.entryType, entryId = event.entryId))
  }

  /**
   * Delivers data entry anonymized event.
   */
  @Suppress("unused")
  @EventHandler
  fun on(event: DataEntryAnonymizedEvent, metaData: Metadata) {
    logger.debug { "Business data entry anonymized $event" }
    dataEntryRepository.findNotDeletedById(dataIdentityString(entryType = event.entryType, entryId = event.entryId))
      .map { oldEntry -> event.toDocument(oldEntry) }.map { dataEntryRepository.save(it) }
      .then(updateDataEntryQuery(QueryDataIdentity(entryType = event.entryType, entryId = event.entryId)))
      .block()
  }

  private fun deleteDataEntry(id: String) {
    dataEntryRepository.findNotDeletedById(id)
      .retryIfEmpty { "Cannot delete data entry '$id' because it does not exist in the database" }
      .map { it.copy(deleted = true, deleteTime = clock.instant()) }
      .flatMap { dataEntryDocument ->
        if (properties.changeTrackingMode == ChangeTrackingMode.CHANGE_STREAM) {
          dataEntryRepository.save(dataEntryDocument)
        } else {
          dataEntryRepository.delete(dataEntryDocument)
            .doOnSuccess { updateMapFilterQuery(dataEntryDocument.dataEntry(), DataEntriesForUserQuery::class.java) }
        }
      }
      .block()
  }

  /**
   * Runs an event replay to fill the mongo task view with events.
   * Just kept as example. Not needed, will be called automatically, because of the global index stored in mongo DB.
   */
  @Suppress("UNUSED")
  fun restore() {
    configuration.getModuleConfiguration("EventProcessor[$PROCESSING_GROUP]")
      .flatMap { it.getOptionalComponent(StreamingEventProcessor::class.java, PROCESSING_GROUP) }
      .ifPresent { processor ->
        logger.info { "VIEW-MONGO-002: Starting mongo view event replay." }
        processor.shutdown()
          .thenCompose { processor.resetTokens() }
          .thenCompose { processor.start() }
          .orTimeout(30, TimeUnit.SECONDS)
          .join()
      }
  }

  private inline fun ifChangeTrackingByEventHandler(block: () -> Mono<Void>): Mono<Void> =
    if (properties.changeTrackingMode == ChangeTrackingMode.EVENT_HANDLER) block() else Mono.empty()

  private fun updateTaskForUserQuery(task: Task): Mono<Void> = ifChangeTrackingByEventHandler {
    updateMapFilterQuery(task, TasksForUserQuery::class.java)
    tasksWithDataEntries(task)
      .doOnNext { updateMapFilterQuery(it, TasksWithDataEntriesForUserQuery::class.java) }
      .then()
  }

  private fun updateDataEntryQuery(identity: DataIdentity): Mono<Void> = ifChangeTrackingByEventHandler {
    dataEntryRepository.findNotDeletedById(identity.asString())
      .map { it.dataEntry() }
      .doOnNext { dataEntry ->
        updateMapFilterQuery(dataEntry, DataEntryForIdentityQuery::class.java)
        updateMapFilterQuery(dataEntry, DataEntriesForUserQuery::class.java)
        updateMapFilterQuery(dataEntry, DataEntriesForDataEntryTypeQuery::class.java)
      }
      .then()
  }

  private fun updateTaskCountByApplicationQuery(applicationName: String): Mono<Void> = ifChangeTrackingByEventHandler {
    taskRepository.findTaskCountForApplication(applicationName)
      .doOnNext { queryUpdateEmitter.emit(TaskCountByApplicationQuery::class.java, { true }, it) }
      .then()
  }

  private fun <T : Any, Q : FilterQuery<T>> updateMapFilterQuery(entry: T?, clazz: Class<Q>) {
    if (entry != null) {
      queryUpdateEmitter.emit(clazz, { query -> query.applyFilter(entry) }, entry)
    }
  }

  private fun tasksWithDataEntries(task: Task): Mono<TaskWithDataEntries> =
    this.dataEntryRepository.findNotDeletedById(task.correlations.map { dataIdentityString(entryType = it.key, entryId = it.value.toString()) })
      .map { it.dataEntry() }
      .collectList()
      .map { TaskWithDataEntries(task = task, dataEntries = it) }

  // MongoDB is eventually consistent. If we process two events for the same task/data entry within a short time interval, e.g. create and delete, we may not
  // find the newly created document in the database yet by the time we process the delete event (especially when readPreference is secondary, so we read from
  // another node than we write to). If we expect a document to exist and don't find it, we wait for a while and periodically try to find it again. Only if
  // after a certain number of retries the document is still not there, we assume it was already deleted (e.g. because the event has been processed before).
  private inline fun <T> Mono<T>.retryIfEmpty(
    numRetries: Long = 5,
    firstBackoff: Duration = Duration.ofMillis(100),
    crossinline logMessage: () -> String
  ): Mono<T> {
    return this.switchIfEmpty(
      Mono.error(MonoIsEmptyException().apply {
        logger.debug { "${logMessage()}, but will retry." }
      })
    ).retryWhen(Retry.backoff(numRetries, firstBackoff))
      .onErrorMap { if (it is IllegalStateException && it.cause is MonoIsEmptyException) it.cause else it }
      .onErrorResume(MonoIsEmptyException::class.java) {
        logger.warn { "${logMessage()} and retries are exhausted." }
        Mono.empty()
      }
  }
}

/**
 * Special exception.
 */
internal class MonoIsEmptyException : RuntimeException("Mono is empty")

internal fun sort(sort: String?): Sort =
  if (sort != null && sort.length > 1) {
    val attribute = sort.substring(1)
      .replace("task.", "")
    when (sort.substring(0, 1)) {
      "+" -> Sort.by(Sort.Direction.ASC, attribute)
      "-" -> Sort.by(Sort.Direction.DESC, attribute)
      else -> Sort.unsorted()
    }
  } else {
    Sort.unsorted()
  }

internal fun sort(sort: List<String>): Sort {
  return if (sort.isNotEmpty()) {
    val combinedSort = sort.map { sort(it) }.filter { it.isSorted }
    if (combinedSort.isEmpty()) Sort.unsorted()
    else combinedSort.reduce { combined, element -> combined.and(element) }
  } else {
    Sort.unsorted()
  }
}
