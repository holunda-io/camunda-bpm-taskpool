package io.holunda.polyflow.datapool.sender

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.holunda.camunda.taskpool.api.business.*
import io.holunda.polyflow.datapool.DataEntrySenderProperties
import io.holunda.polyflow.datapool.projector.DataEntryProjector
import io.holunda.polyflow.datapool.sender.gateway.CommandListGateway
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.messaging.commandhandling.CommandMessage
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.core.annotation.AnnotationMessageTypeResolver
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

internal class DataEntryCommandSenderTest {
  private val sent = mutableListOf<CommandMessage>()
  private val gateway = object : CommandListGateway {
    override fun sendToGateway(commands: List<Any>) {
      sent.addAll(commands.map { it as CommandMessage })
    }
  }
  private val metadata = Metadata.with("tenant", "acme")
  private val change = CreateOrUpdateDataEntryCommand(
    dataEntryChange = DataEntryChange(entryType = "invoice", entryId = "4711", type = "invoice", name = "Invoice", applicationName = "test")
  )
  private val delete = DeleteDataEntryCommand(entryType = "invoice", entryId = "4711")
  private val anonymize = AnonymizeDataEntryCommand(entryType = "invoice", entryId = "4711", anonymizedUsername = "anonymous")

  @AfterEach
  fun clearTransaction() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      finish(TransactionSynchronization.STATUS_ROLLED_BACK)
    }
  }

  @Test
  fun `all data entry commands preserve their payload type and metadata`() {
    val sender = SimpleDataEntryCommandSender(gateway, DataEntrySenderProperties(enabled = true), DataEntryProjector(emptyList()), jacksonObjectMapper())
    sender.sendDataEntryChange(change, metadata)
    sender.sendDataEntryDelete(delete, metadata)
    sender.sendDataEntryAnonymize(anonymize, metadata)
    assertThat(sent.map { it.payloadAs(Any::class.java) }).containsExactly(change, delete, anonymize)
    val resolver = AnnotationMessageTypeResolver()
    sent.zip(listOf(change, delete, anonymize)).forEach { (message, command) ->
      assertThat(message.type()).isEqualTo(resolver.resolveOrThrow(command))
      assertThat(message.metadata()["tenant"]).isEqualTo("acme")
    }
  }

  @Test
  fun `disabled data entry sender sends none of the command types`() {
    val sender = SimpleDataEntryCommandSender(gateway, DataEntrySenderProperties(enabled = false), DataEntryProjector(emptyList()), jacksonObjectMapper())
    sender.sendDataEntryChange(change, metadata)
    sender.sendDataEntryDelete(delete, metadata)
    sender.sendDataEntryAnonymize(anonymize, metadata)
    assertThat(sent).isEmpty()
  }

  @ParameterizedTest
  @ValueSource(booleans = [false, true])
  fun `transactional sender dispatches at the configured phase and cleans the next transaction`(withinTransaction: Boolean) {
    val sender = transactionalSender(withinTransaction)
    TransactionSynchronizationManager.initSynchronization()
    sender.sendDataEntryChange(change, metadata)
    sender.sendDataEntryDelete(delete, metadata)
    assertThat(sent).isEmpty()
    val synchronizations = TransactionSynchronizationManager.getSynchronizations()
    assertThat(synchronizations).hasSize(1)
    synchronizations.forEach { it.beforeCommit(false) }
    assertThat(sent).hasSize(if (withinTransaction) 2 else 0)
    synchronizations.forEach { it.afterCommit() }
    assertThat(sent.map { it.payloadAs(Any::class.java) }).containsExactly(change, delete)
    assertThat(sent).allMatch { it.metadata()["tenant"] == "acme" }
    finish(TransactionSynchronization.STATUS_COMMITTED)

    sent.clear()
    TransactionSynchronizationManager.initSynchronization()
    sender.sendDataEntryAnonymize(anonymize, metadata)
    TransactionSynchronizationManager.getSynchronizations().forEach { it.beforeCommit(false); it.afterCommit() }
    finish(TransactionSynchronization.STATUS_COMMITTED)
    assertThat(sent.map { it.payloadAs(Any::class.java) }).containsExactly(anonymize)
  }

  @Test
  fun `rollback discards buffered commands before a new transaction`() {
    val sender = transactionalSender(false)
    TransactionSynchronizationManager.initSynchronization()
    sender.sendDataEntryChange(change, metadata)
    finish(TransactionSynchronization.STATUS_ROLLED_BACK)
    assertThat(sent).isEmpty()

    TransactionSynchronizationManager.initSynchronization()
    sender.sendDataEntryDelete(delete, metadata)
    TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }
    finish(TransactionSynchronization.STATUS_COMMITTED)
    assertThat(sent.map { it.payloadAs(Any::class.java) }).containsExactly(delete)
  }

  private fun transactionalSender(withinTransaction: Boolean) = DirectTxAwareAccumulatingDataEntryCommandSender(
    gateway, DataEntrySenderProperties(enabled = true, sendWithinTransaction = withinTransaction), DataEntryProjector(emptyList()), jacksonObjectMapper()
  )

  private fun finish(status: Int) {
    TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCompletion(status) }
    TransactionSynchronizationManager.clearSynchronization()
  }
}
