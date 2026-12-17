package io.holunda.polyflow.taskpool.sender.task

import io.holunda.camunda.taskpool.api.task.AssignTaskCommand
import io.holunda.camunda.taskpool.api.task.CompleteTaskCommand
import io.holunda.polyflow.taskpool.sender.SenderProperties
import io.holunda.polyflow.taskpool.sender.TaskSenderProperties
import io.holunda.polyflow.taskpool.sender.gateway.CommandListGateway
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

internal class TransactionalTaskCommandSenderTest {
  private val sent = mutableListOf<Any>()
  private val gateway = object : CommandListGateway {
    override fun sendToGateway(commands: List<Any>) {
      sent.addAll(commands)
    }
  }
  private val assign = AssignTaskCommand(id = "task", assignee = "kermit")
  private val complete = CompleteTaskCommand(id = "task")

  @AfterEach
  fun clearTransaction() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) finish(TransactionSynchronization.STATUS_ROLLED_BACK)
  }

  @ParameterizedTest
  @ValueSource(booleans = [false, true])
  fun `delivery uses the configured commit phase and clears the next transaction`(withinTransaction: Boolean) {
    val sender = sender(withinTransaction)
    TransactionSynchronizationManager.initSynchronization()
    sender.send(assign)
    sender.send(complete)
    assertThat(sent).isEmpty()
    val synchronizations = TransactionSynchronizationManager.getSynchronizations()
    assertThat(synchronizations).hasSize(1)
    synchronizations.forEach { it.beforeCommit(false) }
    assertThat(sent).hasSize(if (withinTransaction) 2 else 0)
    synchronizations.forEach { it.afterCommit() }
    assertThat(sent).containsExactly(assign, complete)
    finish(TransactionSynchronization.STATUS_COMMITTED)

    sent.clear()
    TransactionSynchronizationManager.initSynchronization()
    sender.send(assign)
    TransactionSynchronizationManager.getSynchronizations().forEach { it.beforeCommit(false); it.afterCommit() }
    finish(TransactionSynchronization.STATUS_COMMITTED)
    assertThat(sent).containsExactly(assign)
  }

  @Test
  fun `rollback discards commands before a new transaction`() {
    val sender = sender(false)
    TransactionSynchronizationManager.initSynchronization()
    sender.send(assign)
    finish(TransactionSynchronization.STATUS_ROLLED_BACK)
    assertThat(sent).isEmpty()

    TransactionSynchronizationManager.initSynchronization()
    sender.send(complete)
    TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }
    finish(TransactionSynchronization.STATUS_COMMITTED)
    assertThat(sent).containsExactly(complete)
  }

  private fun sender(withinTransaction: Boolean) = DirectTxAwareAccumulatingEngineTaskCommandSender(
    gateway, { it }, SenderProperties(task = TaskSenderProperties(sendWithinTransaction = withinTransaction))
  )

  private fun finish(status: Int) {
    TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCompletion(status) }
    TransactionSynchronizationManager.clearSynchronization()
  }
}
