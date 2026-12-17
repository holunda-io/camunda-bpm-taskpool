package io.holunda.polyflow.client.camunda

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties

/**
 * Tests engine-client property binding with its real Spring component context.
 */
@SpringBootApplication
@EnableConfigurationProperties(CamundaEngineClientProperties::class)
class CamundaEngineClientPropertiesTestApplication
