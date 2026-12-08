package io.holunda.polyflow.bus.jackson3

import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Type info for all classes using inheritance.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class", include = JsonTypeInfo.As.PROPERTY)
class KotlinTypeInfo
