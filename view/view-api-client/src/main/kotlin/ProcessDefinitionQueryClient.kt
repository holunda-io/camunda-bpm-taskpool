package io.holunda.polyflow.view

import io.holunda.polyflow.view.query.process.ProcessDefinitionsStartableByUserQuery
import org.axonframework.messaging.queryhandling.gateway.QueryGateway
import java.util.concurrent.CompletableFuture

/**
 * Client encapsulating the correct query types (including response types)
 */
open class ProcessDefinitionQueryClient(
  private val queryGateway: QueryGateway
) {

  /**
   * @see io.holunda.polyflow.view.query.process.ProcessDefinitionApi.query
   * @see io.holunda.polyflow.view.query.process.ProcessDefinitionsStartableByUserQuery
   */
  fun query(query: ProcessDefinitionsStartableByUserQuery): CompletableFuture<List<ProcessDefinition>> =
    queryGateway.queryMany(
      query,
      ProcessDefinition::class.java)

}
