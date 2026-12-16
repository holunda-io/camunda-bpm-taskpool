package io.holunda.polyflow.taskpool.core.task

import io.github.oshai.kotlinlogging.KotlinLogging
import io.holunda.camunda.taskpool.api.task.*
import io.holunda.camunda.taskpool.mapper.task.*
import io.holunda.camunda.taskpool.model.Task
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator
import org.axonframework.eventsourcing.annotation.EventSourcingHandler
import org.axonframework.extension.spring.stereotype.EventSourced
import org.axonframework.messaging.commandhandling.annotation.CommandHandler
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.eventhandling.gateway.EventAppender

/**
 * Main representation of the tasks available in the system.
 */
@EventSourced(tagKey = "TaskAggregate", idType = String::class)
class TaskAggregate @EntityCreator constructor() {

  private lateinit var id: String
  internal lateinit var task: Task

  internal var deleted = false
  internal var completed = false

  /**
   * This a non-static handler for create command.
   * The aggregate is created manually to avoid duplication and then the handler is invoked.
   */
  fun handle(command: CreateTaskCommand, metadata: Metadata, eventAppender: EventAppender) {
    logger.debug { "Created new aggregate for task ${command.id}" }
    eventAppender.append(Task.from(command).createdEvent().also { logger.debug { "Created task $it" } })
  }

  /**
   * User assignment handler.
   */
  @CommandHandler
  fun handle(command: AssignTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      if (task.assignee != command.assignee) {
        eventAppender.append(task.assignedEvent(command.assignee).also { logger.debug { "Assigned task ${it.id} to ${it.assignee}" } })
      }
    }
  }

  /**
   * Task completion handler.
   */
  @CommandHandler
  fun handle(command: CompleteTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      if (command.assignee != null) {
        eventAppender.append(task.assignedEvent(command.assignee))
      }
      eventAppender.append(task.completedEvent().also { logger.debug { "Completed task ${it.id} by $it.assignee" } })
    }
  }

  /**
   * Task deletion handler.
   */
  @CommandHandler
  fun handle(command: DeleteTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      eventAppender.append(task.deletedEvent(command.deleteReason).also { logger.debug { "Deleted task ${it.id} with reason ${it.deleteReason}" } })
    }
  }

  /**
   * Handles task attribute update.
   */
  @CommandHandler
  fun handle(command: UpdateAttributeTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      eventAppender.append(task.updateAttributesEvent(Task.from(command), command.enriched).also {
        logger.debug { "Received updateAttributes intent for task $task.id of type ${command.javaClass}" }
      })
    }
  }

  /**
   * Add candidate group.
   */
  @CommandHandler
  fun handle(command: AddCandidateGroupsCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      command.candidateGroups.map { groupId ->
        eventAppender.append(task.addCandidateGroupEvent(groupId = groupId))
      }
    }
  }

  /**
   * Delete candidate group.
   */
  @CommandHandler
  fun handle(command: DeleteCandidateGroupsCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      command.candidateGroups.map { groupId ->
        eventAppender.append(task.removeCandidateGroupEvent(groupId = groupId))
      }
    }
  }

  /**
   * Add candidate user.
   */
  @CommandHandler
  fun handle(command: AddCandidateUsersCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      command.candidateUsers.map { userId ->
        eventAppender.append(task.addCandidateUserEvent(userId = userId))
      }
    }
  }

  /**
   * Delete candidate user.
   */
  @CommandHandler
  fun handle(command: DeleteCandidateUsersCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      command.candidateUsers.map { userId ->
        eventAppender.append(task.removeCandidateUserEvent(userId = userId))
      }
    }
  }

  /**
   * Handles intent to claim the task (sent by the user).
   */
  @CommandHandler
  fun handle(command: ClaimInteractionTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      if (command.assignee != task.assignee) {
        // task is assigned to a different user, un-claim it first
        if (task.assignee != null) {
          eventAppender.append(task.unclaimedEvent())
        }
        eventAppender.append(task.claimedEvent(command.assignee))
      }
    }
  }

  /**
   * Handles intent to un-claim the task (sent by the user).
   */
  @CommandHandler
  fun handle(command: UnclaimInteractionTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed && task.assignee != null) {
      eventAppender.append(task.unclaimedEvent())
    }
  }

  /**
   * Handles intent to complete the task (sent by the user).
   */
  @CommandHandler
  fun handle(command: CompleteInteractionTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {

      if (command.assignee != null) {
        // task assignment if the assignee is set in the command

        if (command.assignee != task.assignee) {

          if (task.assignee != null) {
            // task is assigned, but to a different user, un-claim it first.
            eventAppender.append(task.unclaimedEvent())
          }
          // Smart cast is not possible here, because it is a public API declared in a different module.
          eventAppender.append(task.claimedEvent(command.assignee!!))
        }
      }
      eventAppender.append(task.markToBeCompletedEvent(command.payload))
    }
  }

  /**
   * Handles intent to defer the task (sent by the user).
   */
  @CommandHandler
  fun handle(command: DeferInteractionTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      eventAppender.append(task.deferredEvent(command.followUpDate))
    }
  }

  /**
   * Handles intent to undefer the task (sent by the user).
   */
  @CommandHandler
  fun handle(command: UndeferInteractionTaskCommand, eventAppender: EventAppender) {
    if (!deleted && !completed) {
      eventAppender.append(task.undeferredEvent())
    }
  }

  /**
   * React on task creation.
   */
  @EventSourcingHandler
  fun on(event: TaskCreatedEngineEvent) {
    this.id = event.id // axon framework requirement
    this.task = Task.from(event)
  }

  /**
   * React on attribute updates.
   */
  @EventSourcingHandler
  fun on(event: TaskAttributeUpdatedEngineEvent) {
    this.task.update(Task.from(event))
  }

  /**
   * React on task assignment.
   */
  @EventSourcingHandler
  fun on(event: TaskAssignedEngineEvent) {
    this.task.assignee = event.assignee
  }

  /**
   * React on task completion.
   */
  @EventSourcingHandler
  fun on(event: TaskCompletedEngineEvent) {
    this.completed = true
  }

  /**
   * React on task deletion.
   */
  @EventSourcingHandler
  fun on(event: TaskDeletedEngineEvent) {
    this.deleted = true
  }
}

private val logger = KotlinLogging.logger {}
