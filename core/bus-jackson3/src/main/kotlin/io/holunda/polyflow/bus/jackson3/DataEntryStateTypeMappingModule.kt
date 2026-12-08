package io.holunda.polyflow.bus.jackson3

import io.holunda.camunda.taskpool.api.business.DataEntryState
import io.holunda.camunda.taskpool.api.business.DataEntryStateImpl
import tools.jackson.databind.module.SimpleModule

/**
 * Module to map data entry state.
 */
class DataEntryStateTypeMappingModule : SimpleModule() {
  init {
    addAbstractTypeMapping(DataEntryState::class.java, DataEntryStateImpl::class.java)
  }
}
