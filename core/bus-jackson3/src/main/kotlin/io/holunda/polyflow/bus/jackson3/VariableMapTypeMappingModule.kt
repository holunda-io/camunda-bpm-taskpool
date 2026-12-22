package io.holunda.polyflow.bus.jackson3

import org.camunda.bpm.engine.variable.VariableMap
import org.camunda.bpm.engine.variable.impl.VariableMapImpl
import tools.jackson.databind.module.SimpleModule

/**
 * Module to map camunda variable impl.
 */
class VariableMapTypeMappingModule : SimpleModule() {
  init {
    addAbstractTypeMapping(VariableMap::class.java, VariableMapImpl::class.java)
  }
}
