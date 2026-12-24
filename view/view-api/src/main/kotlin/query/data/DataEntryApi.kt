package io.holunda.polyflow.view.query.data

import io.holunda.polyflow.view.DataEntry
import org.axonframework.messaging.core.Metadata
import org.axonframework.messaging.queryhandling.QueryResponseMessage

/**
 * Defines an API interface for Data Entry Queries.
 */
interface DataEntryApi {

  /**
   * Query data entries for given id.
   * @param query object
   * @param metaData meta of the query, may be empty.
   * @return query result.
   */
  fun query(query: DataEntryForIdentityQuery, metaData: Metadata = Metadata.emptyInstance()): QueryResponseMessage

  /**
   * Query data entries for given type.
   * @param query object
   * @param metaData meta of the query, may be empty.
   * @return query result.
   */
  fun query(query: DataEntriesForDataEntryTypeQuery, metaData: Metadata = Metadata.emptyInstance()): QueryResponseMessage

  /**
   * Query data entries for provided user.
   * @param metaData meta of the query, may be empty.
   * @param query object
   * @return query result.
   */
  fun query(query: DataEntriesForUserQuery, metaData: Metadata = Metadata.emptyInstance()): QueryResponseMessage

  /**
   * Query data entries.
   * @param query object
   * @param metaData meta of the query, may be empty.
   * @return query result.
   */
  fun query(query: DataEntriesQuery, metaData: Metadata = Metadata.emptyInstance()): QueryResponseMessage

}
