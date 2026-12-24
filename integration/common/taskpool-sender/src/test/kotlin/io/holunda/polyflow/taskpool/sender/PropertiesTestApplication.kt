package io.holunda.polyflow.taskpool.sender

import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.context.properties.EnableConfigurationProperties

/**
 * Tests sender property defaults without starting sender components.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@EnableConfigurationProperties(SenderProperties::class)
class PropertiesTestApplication
